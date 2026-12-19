package com.example

import com.example.data.CodeFormatter
import com.example.data.DiagnosticsEngine
import com.example.data.DiffEngine
import com.example.data.GitRepository
import com.example.data.MarkdownRenderer
import com.example.data.SymbolExtractor
import com.example.data.SyntaxHighlighter
import com.example.data.TerminalEngine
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
}
