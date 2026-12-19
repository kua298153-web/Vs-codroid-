package com.example

import com.example.data.CodeFormatter
import com.example.data.DiagnosticsEngine
import com.example.data.DiffEngine
import com.example.data.GitRepository
import com.example.data.LanguageIntelligence
import com.example.data.MarkdownRenderer
import com.example.data.SecurityGuards
import com.example.data.SymbolExtractor
import com.example.data.SyntaxHighlighter
import com.example.data.TerminalEngine
import com.example.data.ToolchainManager
import com.example.data.WorkspaceRepository
import com.example.model.DiagnosticSeverity
import com.example.model.DiffLineKind
import com.example.model.LanguageId
import com.example.model.SymbolKind
import com.example.model.TerminalSession
import com.example.ui.theme.DarkPlusPalette
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VSCodroidEnginesTest {

    @Test
    fun syntaxHighlighterProducesStyledSpansForKotlin() {
        val code = "fun greet(name: String) = \"Hello \$name\" // comment"
        val highlighted = SyntaxHighlighter.highlight(code, LanguageId.KOTLIN, DarkPlusPalette.syntax)
        assertEquals(code, highlighted.text)
        assertTrue(highlighted.spanStyles.size >= 4)
    }

    @Test
    fun diagnosticsDetectsUnclosedBracketAndTodo() {
        val code = "fun broken() {\n    // TODO: fix\n"
        val issues = DiagnosticsEngine.analyzeFile("src/Broken.kt", code, LanguageId.KOTLIN)
        assertTrue(issues.any { it.severity == DiagnosticSeverity.ERROR && it.code == "SYN002" })
        assertTrue(issues.any { it.code == "NOTE001" })
    }

    @Test
    fun diagnosticsValidatesInvalidJson() {
        val invalid = "{ \"key\": }"
        val issues = DiagnosticsEngine.analyzeFile("bad.json", invalid, LanguageId.JSON)
        assertTrue(issues.any { it.severity == DiagnosticSeverity.ERROR && it.code == "JSON001" })
    }

    @Test
    fun symbolExtractorFindsKotlinClassAndFunction() {
        val code = "class DemoService {\n    fun runTask() {}\n}"
        val symbols = SymbolExtractor.extract(code, LanguageId.KOTLIN)
        assertTrue(symbols.any { it.name == "DemoService" && it.kind == SymbolKind.CLASS })
        assertTrue(symbols.any { it.name == "runTask" && it.kind == SymbolKind.FUNCTION })
    }

    @Test
    fun formatterIndentsBraceLanguageAndJson() {
        val raw = "fun test() {\nval x = 1\n}"
        val formatted = CodeFormatter.format(raw, LanguageId.KOTLIN, 4)
        assertEquals("fun test() {\n    val x = 1\n}", formatted)

        val json = "{\"a\":1,\"b\":2}"
        val pretty = CodeFormatter.format(json, LanguageId.JSON, 2)
        assertTrue(pretty.contains("\n"))
    }

    @Test
    fun diffEngineDetectsAddedAndRemovedLines() {
        val lines = DiffEngine.diff("a\nb\nc", "a\nx\nc\nd")
        assertTrue(lines.any { it.kind == DiffLineKind.REMOVED && it.text == "b" })
        assertTrue(lines.any { it.kind == DiffLineKind.ADDED && it.text == "x" })
        assertTrue(lines.any { it.kind == DiffLineKind.ADDED && it.text == "d" })
    }

    @Test
    fun markdownRendererEscapesRawScriptTags() {
        val html = MarkdownRenderer.toSafeHtml("# Title\n<script>alert(1)</script>", isDark = true)
        assertTrue(html.contains("<h1>Title</h1>"))
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun workspaceRepositoryBlocksPathTraversal() {
        val temp = Files.createTempDirectory("vscodroid_test").toFile()
        try {
            val repo = WorkspaceRepository(temp)
            val root = repo.workspaceDir("proj")
            repo.resolveSafe(root, "../../etc/passwd")
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun gitRepositorySupportsInitStageCommitBranchStash() {
        val temp = Files.createTempDirectory("vscodroid_git_test").toFile()
        try {
            val wsRepo = WorkspaceRepository(temp)
            val root = wsRepo.workspaceDir("repo")
            wsRepo.writeFile(root, "Main.kt", "fun main() = println(1)")

            val git = GitRepository(wsRepo)
            val initState = git.init(root)
            assertTrue(initState.initialized)
            assertEquals(1, initState.changes.size)

            git.stageAll(root)
            val commit = git.commit(root, "Initial")
            assertTrue(commit != null)
            assertEquals(0, git.loadState(root).changes.size)

            wsRepo.writeFile(root, "Main.kt", "fun main() = println(2)")
            assertEquals(1, git.loadState(root).changes.size)
            assertTrue(git.stash(root, "wip"))
            assertEquals("fun main() = println(1)", wsRepo.readFile(root, "Main.kt"))
            assertTrue(git.popStash(root))
            assertEquals("fun main() = println(2)", wsRepo.readFile(root, "Main.kt"))

            assertTrue(git.createBranch(root, "feature/ui"))
            assertEquals("feature/ui", git.loadState(root).currentBranch)
            assertTrue(git.checkoutBranch(root, "main"))
            assertEquals("main", git.loadState(root).currentBranch)
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun terminalEngineExecutesWorkspaceBuiltins() = runTest {
        val temp = Files.createTempDirectory("vscodroid_term_test").toFile()
        try {
            val wsRepo = WorkspaceRepository(temp)
            val root = wsRepo.workspaceDir("term")
            val git = GitRepository(wsRepo)
            val engine = TerminalEngine(wsRepo, git)
            val session = TerminalSession(id = "t1", title = "sh #1")

            val touchRes = engine.execute(session, root, "touch hello.txt")
            assertTrue(touchRes.workspaceMutated)

            val lsRes = engine.execute(session, root, "ls")
            assertTrue(lsRes.lines.any { it.text == "hello.txt" })

            val echoRes = engine.execute(session, root, "echo \$EDITOR")
            assertEquals("vscodroid", echoRes.lines.first().text)
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun securityGuardsRejectsZipSlip() {
        val temp = Files.createTempDirectory("vscodroid_zip_test").toFile()
        try {
            SecurityGuards.validateZipEntry(temp, "../../evil.sh")
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun securityGuardsRedactsSecretsAndValidatesHttpUrls() {
        val raw = "Authorization: Bearer abcdef1234567890 token=sk-1234567890abcdefghijklmnop"
        val redacted = SecurityGuards.redactSecrets(raw)
        assertFalse(redacted.contains("abcdef1234567890"))
        assertFalse(redacted.contains("1234567890abcdefghijklmnop"))
        assertTrue(redacted.contains("[REDACTED]"))

        assertTrue(SecurityGuards.isSafeHttpUrl("https://open-vsx.org/api/-/search"))
        assertTrue(SecurityGuards.isSafeHttpUrl("http://localhost:8080/health"))
        assertFalse(SecurityGuards.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(SecurityGuards.isSafeHttpUrl("javascript:alert(1)"))
    }

    @Test
    fun languageIntelligenceProvidesCompletionIndentDefinitionAndLineMath() {
        val code = "fun calculateTotal(items: List<Int>): Int {\n    return items.sum()\n}"
        val completions = LanguageIntelligence.suggestCompletions("$code\ncalc", "$code\ncalc".length, LanguageId.KOTLIN)
        assertTrue(completions.any { it.label == "calculateTotal" })

        val autoIndent = LanguageIntelligence.applyAutoCloseOrIndent("fun demo() {", "fun demo() {\n", 12, 13, 4)
        assertEquals("fun demo() {\n    ", autoIndent?.first)

        val autoClose = LanguageIntelligence.applyAutoCloseOrIndent("val x = ", "val x = (", 8, 9, 4)
        assertEquals("val x = ()", autoClose?.first)
        assertEquals(9, autoClose?.second)

        val def = LanguageIntelligence.findDefinition("calculateTotal", mapOf("src/Cart.kt" to code))
        assertEquals("src/Cart.kt", def?.relativePath)
        assertEquals(1, def?.line)

        val line2Start = LanguageIntelligence.lineToIndex(code, 2)
        assertEquals(2 to 1, LanguageIntelligence.indexToLineCol(code, line2Start))

        val crlf = LanguageIntelligence.convertLineEndings("a\nb\nc", useCrlf = true)
        assertEquals("a\r\nb\r\nc", crlf)
        assertEquals("a\nb\nc", LanguageIntelligence.convertLineEndings(crlf, useCrlf = false))

        val explained = LanguageIntelligence.localExplainFile("src/Cart.kt", code, LanguageId.KOTLIN)
        assertTrue(explained.contains("Offline"))
        assertTrue(explained.contains("calculateTotal"))

        val testDraft = LanguageIntelligence.localDraftTestSkeleton("src/Cart.kt", code, LanguageId.KOTLIN)
        assertTrue(testDraft.contains("test_calculateTotal"))
    }

    @Test
    fun gitRepositorySupportsRestoreAndMergeWithConflictMarkers() {
        val temp = Files.createTempDirectory("vscodroid_git_merge_test").toFile()
        try {
            val wsRepo = WorkspaceRepository(temp)
            val root = wsRepo.workspaceDir("repo")
            wsRepo.writeFile(root, "App.kt", "v1")

            val git = GitRepository(wsRepo)
            git.init(root)
            git.stageAll(root)
            git.commit(root, "Base")

            // Test restoreFile
            wsRepo.writeFile(root, "App.kt", "dirty")
            assertTrue(git.restoreFile(root, "App.kt"))
            assertEquals("v1", wsRepo.readFile(root, "App.kt"))

            // Create feature branch with new file + changed App.kt
            assertTrue(git.createBranch(root, "feature"))
            wsRepo.writeFile(root, "App.kt", "feature-v2")
            wsRepo.writeFile(root, "Helper.kt", "fun help() = Unit")
            git.stageAll(root)
            git.commit(root, "Feature commit")

            // Clean merge back to main
            assertTrue(git.checkoutBranch(root, "main"))
            wsRepo.writeFile(root, "App.kt", "v1")
            val cleanMerge = git.mergeBranch(root, "feature")
            assertEquals(0, cleanMerge.conflicts)
            assertEquals("feature-v2", wsRepo.readFile(root, "App.kt"))
            assertEquals("fun help() = Unit", wsRepo.readFile(root, "Helper.kt"))

            // Conflict merge when working tree diverges from HEAD
            wsRepo.writeFile(root, "App.kt", "main-diverged")
            val conflictMerge = git.mergeBranch(root, "feature")
            assertEquals(1, conflictMerge.conflicts)
            val mergedText = wsRepo.readFile(root, "App.kt")
            assertTrue(mergedText.contains("<<<<<<< main"))
            assertTrue(mergedText.contains("feature-v2"))
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun toolchainProbeAndExtendedTerminalBuiltinsWork() = runTest {
        val temp = Files.createTempDirectory("vscodroid_tools_test").toFile()
        try {
            val report = ToolchainManager.probe(temp)
            assertTrue(report.tools.isNotEmpty())
            assertTrue(report.maxHeapMb > 0)

            val wsRepo = WorkspaceRepository(temp)
            val root = wsRepo.workspaceDir("term2")
            val git = GitRepository(wsRepo)
            val engine = TerminalEngine(wsRepo, git)
            val session = TerminalSession(id = "t2", title = "sh #2")

            wsRepo.writeFile(root, "a.txt", "hello")
            val cpRes = engine.execute(session, root, "cp a.txt b.txt")
            assertTrue(cpRes.workspaceMutated)
            assertEquals("hello", wsRepo.readFile(root, "b.txt"))

            val mvRes = engine.execute(session, root, "mv b.txt c.txt")
            assertTrue(mvRes.workspaceMutated)
            assertEquals("hello", wsRepo.readFile(root, "c.txt"))

            val runtimesRes = engine.execute(session, root, "runtimes")
            assertTrue(runtimesRes.lines.any { it.text.contains("ABI:") })
        } finally {
            temp.deleteRecursively()
        }
    }
}
