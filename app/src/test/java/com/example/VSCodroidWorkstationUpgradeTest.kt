package com.example

import com.example.data.AnsiParser
import com.example.data.DatasetEngine
import com.example.data.GitService
import com.example.data.JupyterConnectionStatus
import com.example.data.JupyterRemoteClient
import com.example.data.LocalPersistentPythonKernel
import com.example.data.LspClient
import com.example.data.LspPosition
import com.example.data.LspSession
import com.example.data.PersistentTerminalSession
import com.example.data.RuntimeHealthStatus
import com.example.data.RuntimeManager
import com.example.data.RuntimeManifestEntry
import com.example.data.ToolchainManager
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VSCodroidWorkstationUpgradeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- Gate A: ANSI Parser & Persistent Interactive Terminal ---

    @Test
    fun ansiParser_stripsControlAndParsesSgrStyles() {
        val raw = "\u001B[1;32mPASS\u001B[0m \u001B[31mFAIL\u001B[0m\u001B]0;title\u0007"
        assertEquals("PASS FAIL", AnsiParser.stripAnsi(raw))

        val spans = AnsiParser.parseSgr(raw)
        assertTrue(spans.size >= 3)
        assertEquals("PASS", spans[0].text)
        assertTrue(spans[0].bold)
        assertEquals(2, spans[0].fgColorIndex)
        assertEquals("FAIL", spans[2].text)
        assertEquals(1, spans[2].fgColorIndex)
    }

    @Test
    fun persistentTerminal_preservesShellStateAcrossCommands() {
        val workDir = tempFolder.newFolder("term_work")
        val session = PersistentTerminalSession(title = "test-sh")
        try {
            session.start(workDir, mapOf("TERM" to "xterm-256color"))
            assertTrue(session.isAlive)
            session.sendLine("export VSCODROID_PERSIST=OK_42")
            session.sendLine("echo VAL=\$VSCODROID_PERSIST")

            val deadline = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < deadline) {
                if (session.state.value.lines.any { it.text.contains("VAL=OK_42") }) break
                Thread.sleep(50)
            }
            assertTrue(
                "Expected shell env var to persist across commands; got: ${session.state.value.lines}",
                session.state.value.lines.any { it.text.contains("VAL=OK_42") },
            )
        } finally {
            session.close()
        }
    }

    // --- Gate B: RuntimeManager SHA-256, Zip Slip, Atomic Rollback & Smoke Test ---

    @Test
    fun runtimeManager_rejectsInvalidManifestAndZipSlip() {
        val root = tempFolder.newFolder("runtimes")
        val manager = RuntimeManager(root)

        val httpEntry = RuntimeManifestEntry(
            id = "bad-http",
            displayName = "Bad",
            version = "1.0",
            abi = "arm64-v8a",
            downloadUrl = "http://example.com/pkg.zip",
            sha256 = "a".repeat(64),
            license = "MIT",
            relativeBinaryPath = "bin/tool",
        )
        assertTrue(manager.isManifestEntryValid(httpEntry).isFailure)

        // Create malicious ZIP with Zip Slip entry
        val evilZip = File(tempFolder.root, "evil.zip")
        ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../escape.sh"))
            zos.write("echo pwned".toByteArray())
            zos.closeEntry()
        }
        val extractTarget = File(root, "extract_test")
        assertTrue(manager.extractZipSafely(evilZip, extractTarget).isFailure)
        assertFalse(File(root, "escape.sh").exists())
    }

    @Test
    fun runtimeManager_verifiesSha256AndRunsRealSmokeTest() {
        val root = tempFolder.newFolder("runtimes_ok")
        val manager = RuntimeManager(root)

        val goodZip = File(tempFolder.root, "tool.zip")
        ZipOutputStream(FileOutputStream(goodZip)).use { zos ->
            zos.putNextEntry(ZipEntry("bin/hello.sh"))
            zos.write("#!/bin/sh\necho HELLO_1.2.3\n".toByteArray())
            zos.closeEntry()
        }
        val sha = manager.computeSha256(goodZip)

        val badEntry = RuntimeManifestEntry(
            id = "hello-tool",
            displayName = "Hello",
            version = "1.2.3",
            abi = "noarch",
            downloadUrl = "https://example.com/hello.zip",
            sha256 = "0".repeat(64),
            license = "MIT",
            relativeBinaryPath = "bin/hello.sh",
            smokeTestArgs = emptyList(),
        )
        val mismatchState = manager.installFromArchive(badEntry, goodZip)
        assertEquals(RuntimeHealthStatus.BROKEN, mismatchState.status)

        val goodEntry = badEntry.copy(sha256 = sha)
        val installState = manager.installFromArchive(goodEntry, goodZip)
        // On writable Linux JVM tmpdir exec is allowed -> HEALTHY; on strict noexec -> EXEC_BLOCKED_NOEXEC
        assertTrue(
            "Unexpected status: ${installState.status} (${installState.lastError})",
            installState.status == RuntimeHealthStatus.HEALTHY ||
                installState.status == RuntimeHealthStatus.EXEC_BLOCKED_NOEXEC,
        )
        if (installState.status == RuntimeHealthStatus.HEALTHY) {
            assertTrue(installState.versionOutput.contains("HELLO_1.2.3"))
        }
        assertTrue(manager.uninstall("hello-tool"))
    }

    // --- Gate C: Local Persistent Python Kernel & Remote Jupyter Protocol ---

    @Test
    fun localPersistentPythonKernel_persistsStateAcrossCells() {
        val pythonBin = ToolchainManager.findBinary("python3")
        org.junit.Assume.assumeNotNull("Container has no python3; skipping live kernel test", pythonBin)

        val kernel = LocalPersistentPythonKernel()
        val workDir = tempFolder.newFolder("nb_work")
        try {
            val cell1 = kernel.execute("x = 40\ndef add_two(v): return v + 2", workDir)
            assertTrue("Cell 1 failed: ${cell1.outputs}", cell1.ok)
            assertEquals(1, cell1.executionCount)

            val cell2 = kernel.execute("print(add_two(x))", workDir)
            assertTrue("Cell 2 failed: ${cell2.outputs}", cell2.ok)
            assertEquals(2, cell2.executionCount)
            assertTrue(
                "Expected cross-cell state output '42', got: ${cell2.outputs}",
                cell2.outputs.any { it.text.trim() == "42" },
            )

            assertTrue(kernel.resetNamespace(workDir))
            val cell3 = kernel.execute("print(x)", workDir)
            assertFalse("Variable should be cleared after reset", cell3.ok)
        } finally {
            kernel.stop()
        }
    }

    @Test
    fun jupyterRemoteClient_validatesUrlsAndParsesProtocolFrames() {
        val client = JupyterRemoteClient()
        assertTrue(client.validateServerUrl("https://my-jupyter.example.com", false).isSuccess)
        assertTrue(client.validateServerUrl("http://remote.example.com:8888", false).isFailure)
        assertTrue(client.validateServerUrl("http://localhost:8888", true).isSuccess)
        assertEquals(JupyterConnectionStatus.DISCONNECTED, client.state.value.status)

        val req = JSONObject(JupyterRemoteClient.buildExecuteRequestJson("m1", "s1", "print(1)"))
        assertEquals("execute_request", req.getJSONObject("header").getString("msg_type"))
        assertEquals("5.3", req.getJSONObject("header").getString("version"))
        assertEquals("print(1)", req.getJSONObject("content").getString("code"))

        client.handleIncomingMessage(
            JSONObject()
                .put("msg_type", "status")
                .put("content", JSONObject().put("execution_state", "busy"))
                .toString()
        )
        assertEquals("busy", client.state.value.kernelState)
    }

    // --- Full LSP JSON-RPC 2.0 Transport Integration Test ---

    @Test
    fun lspSession_roundTripsInitializeDidOpenCompletionAndDiagnostics() = runBlocking {
        val clientToServerIn = PipedInputStream()
        val clientToServerOut = PipedOutputStream(clientToServerIn)
        val serverToClientIn = PipedInputStream()
        val serverToClientOut = PipedOutputStream(serverToClientIn)

        // Spin up an in-process mock LSP server speaking real Content-Length JSON-RPC 2.0
        val serverThread = Thread {
            var carry = ByteArray(0)
            val buf = ByteArray(4096)
            while (true) {
                val n = runCatching { clientToServerIn.read(buf) }.getOrDefault(-1)
                if (n < 0) break
                val combined = carry + buf.copyOf(n)
                val (frames, rem) = LspClient.decodeFrames(combined)
                carry = rem
                for (frame in frames) {
                    val msg = JSONObject(frame)
                    val method = msg.optString("method", "")
                    val id = if (msg.has("id")) msg.optInt("id") else null
                    when (method) {
                        "initialize" -> {
                            val resp = JSONObject()
                                .put("jsonrpc", "2.0")
                                .put("id", id)
                                .put("result", JSONObject().put("capabilities", JSONObject().put("hoverProvider", true)))
                            serverToClientOut.write(LspClient.encodeFrame(resp.toString()))
                            serverToClientOut.flush()
                        }
                        "textDocument/didOpen" -> {
                            val notif = JSONObject()
                                .put("jsonrpc", "2.0")
                                .put("method", "textDocument/publishDiagnostics")
                                .put(
                                    "params",
                                    JSONObject()
                                        .put("uri", "file:///src/Main.kt")
                                        .put(
                                            "diagnostics",
                                            JSONArray().put(
                                                JSONObject()
                                                    .put("range", JSONObject().put("start", JSONObject().put("line", 2).put("character", 4)))
                                                    .put("severity", 1)
                                                    .put("code", "SYN01")
                                                    .put("message", "Test syntax error"),
                                            ),
                                        ),
                                )
                            serverToClientOut.write(LspClient.encodeFrame(notif.toString()))
                            serverToClientOut.flush()
                        }
                        "textDocument/completion" -> {
                            val resp = JSONObject()
                                .put("jsonrpc", "2.0")
                                .put("id", id)
                                .put(
                                    "result",
                                    JSONArray().put(JSONObject().put("label", "println").put("detail", "Unit")),
                                )
                            serverToClientOut.write(LspClient.encodeFrame(resp.toString()))
                            serverToClientOut.flush()
                        }
                        "shutdown" -> {
                            val resp = JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", JSONObject.NULL)
                            serverToClientOut.write(LspClient.encodeFrame(resp.toString()))
                            serverToClientOut.flush()
                        }
                        "exit" -> return@Thread
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        val session = LspSession(serverToClientIn, clientToServerOut, "mock-lsp")
        val receivedDiags = mutableListOf<String>()
        session.addDiagnosticsListener { _, diags ->
            diags.forEach { receivedDiags.add("${it.code}:${it.line}:${it.col}") }
        }

        val initRes = session.initialize("file:///workspace")
        assertTrue(initRes.isSuccess)
        assertTrue(session.initialized)

        session.didOpen("file:///src/Main.kt", "kotlin", "fun main() {}")
        session.didChange("file:///src/Main.kt", "fun main() { println() }")

        val items = session.completion("file:///src/Main.kt", LspPosition(0, 15))
        assertEquals(1, items.size)
        assertEquals("println", items[0].label)

        Thread.sleep(100)
        assertTrue("Expected published diagnostic SYN01:3:5, got $receivedDiags", receivedDiags.contains("SYN01:3:5"))

        session.shutdownAndExit()
        serverThread.join(1000)
    }

    // --- Real Eclipse JGit Engine Tests ---

    @Test
    fun gitService_realJGitInitCommitBranchMergeAndConflict() {
        val repoDir = tempFolder.newFolder("real_git_repo")
        val gitService = GitService()

        assertTrue(gitService.init(repoDir).ok)
        assertTrue(gitService.isRealGitRepo(repoDir))

        val fileA = File(repoDir, "app.txt")
        fileA.writeText("line 1\n")
        assertTrue(gitService.stageAll(repoDir).ok)
        val first = gitService.commit(repoDir, "Initial JGit commit")
        assertNotNull(first)

        // Create feature branch and edit app.txt
        assertTrue(gitService.createBranch(repoDir, "feature", checkout = true).ok)
        fileA.writeText("feature change\n")
        assertTrue(gitService.stageAll(repoDir).ok)
        assertNotNull(gitService.commit(repoDir, "Feature edit"))

        // Switch back to main and make conflicting edit
        assertTrue(gitService.checkout(repoDir, "main").ok)
        fileA.writeText("main change\n")
        assertTrue(gitService.stageAll(repoDir).ok)
        assertNotNull(gitService.commit(repoDir, "Main edit"))

        val state = gitService.loadState(repoDir)
        assertTrue(state.initialized)
        assertEquals("main", state.currentBranch)
        assertTrue(state.branches.contains("feature"))
        assertTrue(state.commits.size >= 2)
        assertEquals("main change\n", gitService.headContent(repoDir, "app.txt"))

        val mergeRes = gitService.merge(repoDir, "feature")
        assertTrue("Expected merge conflict between main and feature", mergeRes.conflicts > 0)
    }

    // --- RFC-4180 Multiline Quoted CSV Streaming Tests ---

    @Test
    fun datasetEngine_parsesMultilineQuotedCsvAndCapsRows() {
        val csv = "id,note,score\r\n" +
            "1,\"hello\nworld \"\"quoted\"\"\",95.5\r\n" +
            "2,\"lineA, lineB\",80.0\r\n" +
            "3,simple,70\r\n"

        val preview = DatasetEngine.parseCsvOrTsv(csv, ',', maxRows = 2)
        assertEquals(listOf("id", "note", "score"), preview.columns)
        assertEquals(2, preview.rows.size)
        assertTrue(preview.truncated)
        assertEquals("hello\nworld \"quoted\"", preview.rows[0][1])
        assertEquals("lineA, lineB", preview.rows[1][1])
        assertEquals("float", preview.profiles[2].inferredType)
    }
}
