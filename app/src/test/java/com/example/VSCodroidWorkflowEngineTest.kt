package com.example

import com.example.data.DapEvent
import com.example.data.DapSession
import com.example.data.GitRepository
import com.example.data.LspClient
import com.example.data.ProcessExecutor
import com.example.data.ProcessHandle
import com.example.data.ProcessRequest
import com.example.data.TaskRunner
import com.example.data.TerminalEngine
import com.example.data.ToolchainManager
import com.example.data.WorkspaceRepository
import com.example.model.DiagnosticSeverity
import com.example.model.TaskConfig
import com.example.model.TaskRunStatus
import com.example.model.TerminalLineKind
import com.example.model.TerminalSession
import com.example.model.TestStatus
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VSCodroidWorkflowEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newWorkspace(): Pair<WorkspaceRepository, File> {
        val base = tempFolder.newFolder("ws-base-${System.nanoTime()}")
        val repo = WorkspaceRepository(base)
        val root = repo.workspaceDir("project")
        return repo to root
    }

    // --- ProcessExecutor tests ---

    @Test
    fun processExecutor_capturesStdoutStderrExitCodeAndEnv() {
        val (_, root) = newWorkspace()
        val stdoutLines = CopyOnWriteArrayList<String>()
        val stderrLines = CopyOnWriteArrayList<String>()

        val ok = ProcessExecutor.execute(
            request = ProcessRequest(
                command = "echo \"hello=\$MY_VAR\" && echo \"warn_out\" 1>&2",
                isShellCommand = true,
                cwd = root,
                env = mapOf("MY_VAR" to "vscodroid"),
                timeoutMs = 5_000L,
                workspaceRoot = root,
            ),
            onStdoutLine = { stdoutLines.add(it) },
            onStderrLine = { stderrLines.add(it) },
        )
        assertTrue("Expected success, got err=${ok.errorMessage} exit=${ok.exitCode}", ok.succeeded)
        assertEquals(0, ok.exitCode)
        assertTrue(ok.stdout.contains("hello=vscodroid"))
        assertTrue(ok.stderr.contains("warn_out"))
        assertTrue(stdoutLines.any { it.contains("hello=vscodroid") })
        assertTrue(stderrLines.any { it.contains("warn_out") })

        val fail = ProcessExecutor.execute(
            request = ProcessRequest(
                command = "exit 7",
                isShellCommand = true,
                cwd = root,
                timeoutMs = 5_000L,
                workspaceRoot = root,
            )
        )
        assertFalse(fail.succeeded)
        assertEquals(7, fail.exitCode)
    }

    @Test
    fun processExecutor_processModeDoesNotInterpolateShellMetacharacters() {
        val (_, root) = newWorkspace()
        val sentinel = File(root, "injected.txt")
        val echoBin = ToolchainManager.findBinary("echo")
        assumeNotNull("echo binary required", echoBin)

        val outcome = ProcessExecutor.execute(
            request = ProcessRequest(
                command = "echo",
                args = listOf("safe; touch ${sentinel.absolutePath}"),
                isShellCommand = false,
                cwd = root,
                timeoutMs = 5_000L,
                workspaceRoot = root,
            )
        )
        assertTrue(outcome.succeeded)
        assertFalse("Shell metacharacter must not execute in process mode", sentinel.exists())
        assertTrue(outcome.stdout.contains("; touch"))
    }

    @Test
    fun processExecutor_cancelsRunningProcessAndHandlesTimeout() {
        val (_, root) = newWorkspace()
        val handle = ProcessHandle()
        val killer = thread(start = true) {
            Thread.sleep(250L)
            handle.cancel()
        }
        val cancelled = ProcessExecutor.execute(
            request = ProcessRequest(
                command = "sleep 15",
                isShellCommand = true,
                cwd = root,
                timeoutMs = 10_000L,
                workspaceRoot = root,
            ),
            handle = handle,
        )
        killer.join(2_000L)
        assertTrue("Expected process cancellation", cancelled.cancelled)
        assertFalse(cancelled.succeeded)

        val timedOut = ProcessExecutor.execute(
            request = ProcessRequest(
                command = "sleep 5",
                isShellCommand = true,
                cwd = root,
                timeoutMs = 250L,
                workspaceRoot = root,
            )
        )
        assertTrue("Expected timeout", timedOut.timedOut)
        assertFalse(timedOut.succeeded)
    }

    @Test
    fun processExecutor_redactsSecretsAndReportsMissingExecutable() {
        val (_, root) = newWorkspace()
        val secretOut = ProcessExecutor.execute(
            request = ProcessRequest(
                command = "echo 'API_KEY=AIzaSy123456789012345678901234567890'",
                isShellCommand = true,
                cwd = root,
                timeoutMs = 5_000L,
                workspaceRoot = root,
            )
        )
        assertTrue(secretOut.succeeded)
        assertFalse("Secret should be redacted", secretOut.stdout.contains("AIzaSy123456789012345678901234567890"))

        val missing = ProcessExecutor.execute(
            request = ProcessRequest(
                command = "nonexistent_vscodroid_binary_xyz",
                isShellCommand = false,
                cwd = root,
                timeoutMs = 2_000L,
                workspaceRoot = root,
            )
        )
        assertFalse(missing.succeeded)
        assertNull(missing.exitCode)
        assertNotNull(missing.errorMessage)
    }

    // --- TaskRunner parsing, dependencies, cycles, and problem matchers ---

    @Test
    fun taskRunner_parsesFullTasksJsonSchemaAndReportsMalformedConfigs() {
        val (repo, root) = newWorkspace()
        val runner = TaskRunner(repo)

        val validJson = """
            {
              "version": "2.0.0",
              "tasks": [
                {
                  "label": "Prepare",
                  "type": "shell",
                  "command": "echo prep",
                  "group": { "kind": "build", "isDefault": true },
                  "options": { "cwd": "${'$'}{workspaceFolder}/sub", "env": { "MODE": "ci" } },
                  "problemMatcher": ["${'$'}kotlin"],
                  "timeoutSeconds": 30
                },
                {
                  "label": "Verify",
                  "type": "process",
                  "command": "echo",
                  "args": ["done"],
                  "dependsOn": ["Prepare"],
                  "group": "test"
                }
              ]
            }
        """.trimIndent()
        File(root, ".vscode").mkdirs()
        File(root, ".vscode/tasks.json").writeText(validJson)

        val loaded = runner.loadTasksWithDiagnostics(root)
        assertNull("Expected no errors, got ${loaded.error}", loaded.error)
        assertEquals(2, loaded.tasks.size)
        assertEquals("build", loaded.tasks[0].group)
        assertEquals("ci", loaded.tasks[0].env["MODE"])
        assertEquals(listOf("\$kotlin"), loaded.tasks[0].problemMatcher)
        assertEquals(30, loaded.tasks[0].timeoutSeconds)
        assertEquals(listOf("Prepare"), loaded.tasks[1].dependsOn)
        assertEquals(listOf("done"), loaded.tasks[1].args)

        // Malformed JSON
        File(root, ".vscode/tasks.json").writeText("{ not valid json")
        val bad = runner.loadTasksWithDiagnostics(root)
        assertNotNull("Expected malformed JSON diagnostic", bad.error)
        assertTrue(bad.error!!.contains("Malformed"))

        // Duplicate label, unsupported type, missing command
        val invalidEntries = """
            {
              "tasks": [
                { "label": "Dup", "type": "shell", "command": "echo 1" },
                { "label": "Dup", "type": "shell", "command": "echo 2" },
                { "label": "BadType", "type": "magic", "command": "echo 3" },
                { "label": "NoCmd", "type": "shell", "command": "" }
              ]
            }
        """.trimIndent()
        File(root, ".vscode/tasks.json").writeText(invalidEntries)
        val diagResult = runner.loadTasksWithDiagnostics(root)
        val diagErr = checkNotNull(diagResult.error) { "Expected task config validation errors" }
        assertTrue(diagErr.contains("Duplicate"))
        assertTrue(diagErr.contains("unsupported type"))
        assertTrue(diagErr.contains("missing required 'command'"))
    }

    @Test
    fun taskRunner_executesDependenciesInOrderAndRejectsCyclesAndCwdEscape() {
        val (repo, root) = newWorkspace()
        val runner = TaskRunner(repo)
        val logFile = File(root, "order.log")

        val tA = TaskConfig("A", "shell", "echo A >> order.log")
        val tB = TaskConfig("B", "shell", "echo B >> order.log", dependsOn = listOf("A"))
        val tC = TaskConfig("C", "shell", "echo C >> order.log", dependsOn = listOf("B"))

        val execRes = runner.executeTask(root, tC, listOf(tA, tB, tC))
        assertEquals(TaskRunStatus.SUCCEEDED, execRes.record.status)
        assertEquals(listOf("A", "B", "C"), execRes.record.executedSteps)
        assertEquals(listOf("A", "B", "C"), logFile.readLines().map { it.trim() })

        // Cycle detection: X -> Y -> X
        val tX = TaskConfig("X", "shell", "echo X", dependsOn = listOf("Y"))
        val tY = TaskConfig("Y", "shell", "echo Y", dependsOn = listOf("X"))
        val cycleRes = runner.executeTask(root, tX, listOf(tX, tY))
        assertEquals(TaskRunStatus.FAILED, cycleRes.record.status)
        assertTrue(cycleRes.record.errorSummary.contains("cycle", ignoreCase = true))

        // Self-cycle
        val tSelf = TaskConfig("Self", "shell", "echo self", dependsOn = listOf("Self"))
        assertTrue(runner.resolveExecutionPlan(tSelf, listOf(tSelf)).isFailure)

        // Missing dependency
        val tMissing = TaskConfig("Run", "shell", "echo run", dependsOn = listOf("DoesNotExist"))
        val missingRes = runner.executeTask(root, tMissing, listOf(tMissing))
        assertEquals(TaskRunStatus.FAILED, missingRes.record.status)
        assertTrue(missingRes.record.errorSummary.contains("Missing dependency"))

        // cwd escape rejected
        val tEscape = TaskConfig("Escape", "shell", "pwd", cwd = "../../..")
        val escapeRes = runner.executeTask(root, tEscape, listOf(tEscape))
        assertEquals(TaskRunStatus.FAILED, escapeRes.record.status)
        assertTrue(escapeRes.record.errorSummary.contains("escapes workspace root"))
    }

    @Test
    fun taskRunner_parsesProblemMatchersIntoDiagnostics() {
        val (repo, root) = newWorkspace()
        val runner = TaskRunner(repo)
        val sampleOutput = """
            e: ${root.canonicalPath}/src/Main.kt:14:5 Unresolved reference: foo
            src/app.js:8:12: warning: Unused variable 'x'
              File "tests/test_app.py", line 22, in test_calc
            AssertionError: 1 != 2
        """.trimIndent()

        val diags = runner.parseProblemMatches(sampleOutput, listOf("\$kotlin", "\$python"), root)
        assertEquals(3, diags.size)
        assertEquals("src/Main.kt", diags[0].relativePath)
        assertEquals(14, diags[0].line)
        assertEquals(DiagnosticSeverity.ERROR, diags[0].severity)
        assertEquals("src/app.js", diags[1].relativePath)
        assertEquals(DiagnosticSeverity.WARNING, diags[1].severity)
        assertEquals("tests/test_app.py", diags[2].relativePath)
        assertEquals(22, diags[2].line)
        assertTrue(diags[2].message.contains("AssertionError"))
    }

    // --- Honest test runner detection & execution ---

    @Test
    fun testRunner_neverReportsStaticFilesAsPassed() {
        val (repo, root) = newWorkspace()
        val runner = TaskRunner(repo)

        // Empty workspace -> NOT_RUN
        val emptyResults = runner.runTests(root)
        assertEquals(1, emptyResults.size)
        assertEquals(TestStatus.NOT_RUN, emptyResults[0].status)

        // Workspace containing Kotlin test file without Gradle project/runner -> UNSUPPORTED (never PASSED!)
        repo.writeFile(root, "tests/SampleTest.kt", "class SampleTest { fun testMath() { assert(1 + 1 == 2) } }")
        val unsupportedResults = runner.runTests(root)
        assertEquals(1, unsupportedResults.size)
        assertEquals(TestStatus.UNSUPPORTED, unsupportedResults[0].status)
        assertTrue(unsupportedResults.none { it.status == TestStatus.PASSED })
    }

    @Test
    fun testRunner_executesRealPythonUnittestPassAndFail() {
        val pythonBin = ToolchainManager.findBinary("python3")
        assumeNotNull("python3 required for real unittest execution test", pythonBin)

        val (repo, root) = newWorkspace()
        val runner = TaskRunner(repo)

        // Passing test
        repo.writeFile(
            root,
            "tests/test_pass.py",
            """
            import unittest
            class MathTest(unittest.TestCase):
                def test_add(self):
                    self.assertEqual(2 + 2, 4)
            """.trimIndent() + "\n"
        )
        val passResults = runner.runTests(root)
        assertTrue("Expected python unittest to pass: $passResults", passResults.any { it.status == TestStatus.PASSED })
        assertTrue(passResults.none { it.status == TestStatus.FAILED })

        // Failing test
        repo.writeFile(
            root,
            "tests/test_fail.py",
            """
            import unittest
            class FailTest(unittest.TestCase):
                def test_broken(self):
                    self.assertEqual(1, 2)
            """.trimIndent() + "\n"
        )
        val failResults = runner.runTests(root)
        assertTrue("Expected failing test to report FAILED: $failResults", failResults.any { it.status == TestStatus.FAILED })
    }

    // --- DAP transport round-trip test ---

    @Test
    fun dapSession_completesFramedHandshakeLaunchBreakpointsAndStep() = runBlocking {
        val clientToServerIn = PipedInputStream(65_536)
        val clientToServerOut = PipedOutputStream(clientToServerIn)
        val serverToClientIn = PipedInputStream(65_536)
        val serverToClientOut = PipedOutputStream(serverToClientIn)

        val events = CopyOnWriteArrayList<DapEvent>()
        val serverThread = thread(start = true, isDaemon = true) {
            fun sendMsg(obj: JSONObject) {
                val frame = LspClient.encodeFrame(obj.toString())
                serverToClientOut.write(frame)
                serverToClientOut.flush()
            }

            var carry = ByteArray(0)
            val buf = ByteArray(4096)
            while (true) {
                val n = runCatching { clientToServerIn.read(buf) }.getOrDefault(-1)
                if (n < 0) break
                val combined = ByteArrayOutputStream(carry.size + n).apply {
                    write(carry); write(buf, 0, n)
                }.toByteArray()
                val (frames, rem) = LspClient.decodeFrames(combined)
                carry = rem
                for (raw in frames) {
                    val req = JSONObject(raw)
                    val seq = req.getInt("seq")
                    val cmd = req.getString("command")
                    when (cmd) {
                        "initialize" -> sendMsg(
                            JSONObject().put("type", "response").put("request_seq", seq).put("command", cmd).put("success", true)
                                .put("body", JSONObject().put("supportsConfigurationDoneRequest", true))
                        )
                        "launch" -> sendMsg(
                            JSONObject().put("type", "response").put("request_seq", seq).put("command", cmd).put("success", true)
                        )
                        "setBreakpoints" -> {
                            val bps = req.getJSONObject("arguments").getJSONArray("breakpoints")
                            sendMsg(
                                JSONObject().put("type", "response").put("request_seq", seq).put("command", cmd).put("success", true)
                                    .put("body", JSONObject().put("breakpoints", bps))
                            )
                        }
                        "configurationDone" -> {
                            sendMsg(JSONObject().put("type", "response").put("request_seq", seq).put("command", cmd).put("success", true))
                            sendMsg(
                                JSONObject().put("type", "event").put("event", "stopped")
                                    .put("body", JSONObject().put("reason", "breakpoint").put("threadId", 1))
                            )
                        }
                        "stackTrace" -> sendMsg(
                            JSONObject().put("type", "response").put("request_seq", seq).put("command", cmd).put("success", true)
                                .put(
                                    "body",
                                    JSONObject().put(
                                        "stackFrames",
                                        JSONArray().put(
                                            JSONObject().put("name", "main").put("line", 12)
                                                .put("source", JSONObject().put("path", "/tmp/main.py"))
                                        )
                                    )
                                )
                        )
                        "next" -> sendMsg(
                            JSONObject().put("type", "response").put("request_seq", seq).put("command", cmd).put("success", true)
                        )
                        "disconnect" -> {
                            sendMsg(JSONObject().put("type", "response").put("request_seq", seq).put("command", cmd).put("success", true))
                            return@thread
                        }
                    }
                }
            }
        }

        val session = DapSession(serverToClientIn, clientToServerOut, "mock-adapter")
        session.addEventListener { events.add(it) }
        val (_, root) = newWorkspace()

        assertTrue(session.initialize().isSuccess)
        assertTrue(session.launch("/tmp/main.py", emptyList(), root, stopOnEntry = true).isSuccess)
        val bpLines = session.setBreakpoints("/tmp/main.py", setOf(12, 24)).getOrThrow()
        assertEquals(listOf(12, 24), bpLines)
        assertTrue(session.configurationDone().isSuccess)

        // Wait briefly for stopped event
        val deadline = System.currentTimeMillis() + 2_000L
        while (events.none { it is DapEvent.Stopped } && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L)
        }
        assertTrue("Expected DAP stopped event", events.any { it is DapEvent.Stopped })

        val frames = session.stackTrace(1)
        assertEquals(1, frames.size)
        assertEquals("main", frames[0].functionName)
        assertEquals(12, frames[0].line)

        assertTrue(session.next(1).isSuccess)
        session.disconnect()
        serverThread.join(2_000L)
    }

    @Test
    fun terminalEngine_executesShellCommandWithExitCodeAndRedaction() = runBlocking {
        val (repo, root) = newWorkspace()
        val git = GitRepository(repo)
        val engine = TerminalEngine(repo, git)
        val session = TerminalSession(id = "term-exec", title = "sh")

        val res = engine.execute(session, root, "sh -c 'echo ok; echo err_line 1>&2; echo API_KEY=AIzaSy123456789012345678901234567890; exit 9'")
        assertTrue("Expected stdout line 'ok': ${res.lines}", res.lines.any { it.text == "ok" && it.kind == TerminalLineKind.OUTPUT })
        assertTrue("Expected stderr line 'err_line': ${res.lines}", res.lines.any { it.text == "err_line" && it.kind == TerminalLineKind.ERROR })
        assertTrue("Expected exit code 9: ${res.lines}", res.lines.any { it.text == "[exit 9]" && it.kind == TerminalLineKind.SYSTEM })
        assertFalse("Secret must be redacted", res.lines.any { it.text.contains("AIzaSy123456789012345678901234567890") })
    }
}
