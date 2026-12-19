package com.example.data

import com.example.model.Diagnostic
import com.example.model.DiffLine
import com.example.model.DiffLineKind
import com.example.model.LanguageId
import com.example.model.SearchHit

data class CodeSnippet(
    val id: String,
    val title: String,
    val language: LanguageId,
    val prefix: String,
    val body: String,
)

data class CompletionSuggestion(
    val label: String,
    val insertText: String,
    val kind: String, // "kw" | "sym" | "snip"
    val detail: String = "",
)

object LanguageIntelligence {

    val builtInSnippets: List<CodeSnippet> = listOf(
        CodeSnippet("kt_fun", "Kotlin function", LanguageId.KOTLIN, "fun", "fun name(arg: String): Unit {\n    \n}"),
        CodeSnippet("kt_data", "Kotlin data class", LanguageId.KOTLIN, "data", "data class Model(\n    val id: Int,\n    val name: String,\n)"),
        CodeSnippet("kt_try", "Kotlin try/catch", LanguageId.KOTLIN, "try", "try {\n    \n} catch (e: Exception) {\n    println(e.message)\n}"),
        CodeSnippet("kt_test", "Kotlin unit test", LanguageId.KOTLIN, "test", "@Test\nfun testBehavior() {\n    // Arrange & Act & Assert\n}"),
        CodeSnippet("py_def", "Python function", LanguageId.PYTHON, "def", "def function_name(param):\n    \"\"\"Summary.\"\"\"\n    pass\n"),
        CodeSnippet("py_cls", "Python dataclass", LanguageId.PYTHON, "class", "@dataclass\nclass Item:\n    name: str\n    value: int = 0\n"),
        CodeSnippet("js_fn", "JS async function", LanguageId.JAVASCRIPT, "afn", "async function fetchData(url) {\n    const res = await fetch(url);\n    return res.json();\n}"),
        CodeSnippet("html_doc", "HTML5 boilerplate", LanguageId.HTML, "html5", "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\" />\n  <title>Page</title>\n</head>\n<body>\n  <h1>Hello</h1>\n</body>\n</html>"),
        CodeSnippet("sql_sel", "SQL SELECT", LanguageId.SQL, "sel", "SELECT id, name\nFROM table_name\nWHERE active = 1\nORDER BY id DESC;"),
        CodeSnippet("sh_guard", "Shell strict header", LanguageId.SHELL, "strict", "#!/usr/bin/env sh\nset -eu\n"),
    )

    private val commonKeywords = mapOf(
        LanguageId.KOTLIN to listOf("fun", "val", "var", "class", "data class", "interface", "object", "when", "return", "private", "override", "suspend", "try", "catch", "println"),
        LanguageId.JAVA to listOf("public", "private", "class", "interface", "void", "return", "static", "final", "new", "try", "catch"),
        LanguageId.PYTHON to listOf("def", "class", "import", "from", "return", "if", "elif", "else", "for", "with", "async", "await", "try", "except", "print"),
        LanguageId.JAVASCRIPT to listOf("const", "let", "function", "async", "await", "return", "import", "export", "class", "try", "catch", "console.log"),
        LanguageId.TYPESCRIPT to listOf("const", "let", "function", "interface", "type", "async", "await", "return", "import", "export", "class", "readonly"),
        LanguageId.HTML to listOf("div", "section", "main", "header", "button", "input", "form", "style", "script", "meta", "title"),
        LanguageId.CSS to listOf("display", "flex", "grid", "padding", "margin", "background", "color", "border-radius", "font-size"),
        LanguageId.SQL to listOf("SELECT", "FROM", "WHERE", "INSERT INTO", "UPDATE", "DELETE FROM", "JOIN", "GROUP BY", "ORDER BY", "LIMIT"),
        LanguageId.SHELL to listOf("echo", "export", "mkdir", "grep", "find", "chmod", "git status", "git commit"),
    )

    fun currentWordPrefix(text: String, cursorIndex: Int): String {
        val safeCursor = cursorIndex.coerceIn(0, text.length)
        var start = safeCursor
        while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_')) {
            start--
        }
        return text.substring(start, safeCursor)
    }

    fun suggestCompletions(
        text: String,
        cursorIndex: Int,
        language: LanguageId,
    ): List<CompletionSuggestion> {
        val prefix = currentWordPrefix(text, cursorIndex)
        if (prefix.isEmpty()) return emptyList()
        val lower = prefix.lowercase()
        val out = mutableListOf<CompletionSuggestion>()

        // Snippets matching prefix
        builtInSnippets.filter {
            (it.language == language || language == LanguageId.PLAIN) &&
                it.prefix.lowercase().startsWith(lower)
        }.forEach { s ->
            out.add(CompletionSuggestion(s.prefix, s.body, "snip", s.title))
        }

        // Keywords matching prefix
        commonKeywords[language].orEmpty()
            .filter { it.lowercase().startsWith(lower) && it != prefix }
            .take(6)
            .forEach { kw ->
                out.add(CompletionSuggestion(kw, kw, "kw", language.label))
            }

        // Document identifiers matching prefix
        Regex("\\b[A-Za-z_][A-Za-z0-9_]{2,}\\b")
            .findAll(text)
            .map { it.value }
            .distinct()
            .filter { it.lowercase().startsWith(lower) && it != prefix }
            .take(8)
            .forEach { sym ->
                if (out.none { it.label == sym }) {
                    out.add(CompletionSuggestion(sym, sym, "sym", "In file"))
                }
            }

        return out.take(10)
    }

    fun findDefinition(
        symbol: String,
        files: Map<String, String>,
    ): SearchHit? {
        if (symbol.isBlank()) return null
        val defRegex = Regex("\\b(?:class|interface|object|fun|def|function|struct|enum|trait|type)\\s+${Regex.escape(symbol)}\\b")
        for ((rel, content) in files) {
            content.split('\n').forEachIndexed { idx, line ->
                val match = defRegex.find(line)
                if (match != null) {
                    return SearchHit(rel, idx + 1, line.trim().take(120), match.range.first, match.range.last + 1)
                }
            }
        }
        return null
    }

    fun applyAutoCloseOrIndent(
        oldText: String,
        newText: String,
        oldCursor: Int,
        newCursor: Int,
        tabSize: Int,
    ): Pair<String, Int>? {
        if (newText.length != oldText.length + 1 || newCursor <= 0 || newCursor > newText.length) return null
        val inserted = newText[newCursor - 1]
        val nextChar = newText.getOrNull(newCursor)

        // Smart auto-indent on newline
        if (inserted == '\n') {
            val lineStart = newText.lastIndexOf('\n', (newCursor - 2).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
            val prevLine = newText.substring(lineStart, (newCursor - 1).coerceAtLeast(lineStart))
            val leadingSpaces = prevLine.takeWhile { it == ' ' || it == '\t' }
            val trimmed = prevLine.trimEnd()
            val extraIndent = if (trimmed.endsWith("{") || trimmed.endsWith(":") || trimmed.endsWith("(")) {
                " ".repeat(tabSize.coerceIn(2, 4))
            } else ""
            val indent = leadingSpaces + extraIndent
            if (indent.isNotEmpty()) {
                val updated = newText.substring(0, newCursor) + indent + newText.substring(newCursor)
                return updated to (newCursor + indent.length)
            }
        }

        // Auto-close brackets and quotes when not inside an alphanumeric word
        val closing = when (inserted) {
            '(' -> ')'
            '{' -> '}'
            '[' -> ']'
            '"' -> '"'
            '\'' -> '\''
            else -> null
        } ?: return null

        if (nextChar != null && (nextChar.isLetterOrDigit() || nextChar == closing)) return null
        val updated = newText.substring(0, newCursor) + closing + newText.substring(newCursor)
        return updated to newCursor
    }

    fun indexToLineCol(text: String, cursorIndex: Int): Pair<Int, Int> {
        val safe = cursorIndex.coerceIn(0, text.length)
        val before = text.substring(0, safe)
        val line = before.count { it == '\n' } + 1
        val lastNl = before.lastIndexOf('\n')
        val col = safe - lastNl
        return line to col
    }

    fun lineToIndex(text: String, targetLine: Int): Int {
        if (targetLine <= 1) return 0
        var line = 1
        for (i in text.indices) {
            if (text[i] == '\n') {
                line++
                if (line == targetLine) return i + 1
            }
        }
        return text.length
    }

    fun convertLineEndings(text: String, useCrlf: Boolean): String {
        val lf = text.replace("\r\n", "\n").replace('\r', '\n')
        return if (useCrlf) lf.replace("\n", "\r\n") else lf
    }

    // --- Honest local deterministic code-assist tools (offline, zero cloud AI) ---

    fun localExplainFile(path: String, content: String, language: LanguageId): String {
        val lines = content.split('\n')
        val symbols = SymbolExtractor.extract(content, language)
        val diags = DiagnosticsEngine.analyzeFile(path, content, language)
        return buildString {
            appendLine("[Local Static Analysis — Offline, no AI API used]")
            appendLine("File: $path (${language.label}, ${lines.size} lines, ${content.length} chars)")
            appendLine("Symbols found (${symbols.size}):")
            if (symbols.isEmpty()) {
                appendLine("  • None extracted")
            } else {
                symbols.take(15).forEach { appendLine("  • [${it.kind.shortLabel}] ${it.name} (line ${it.line})") }
            }
            appendLine("Diagnostics: ${diags.size} item(s)")
        }.trimEnd()
    }

    fun localReviewDiagnostics(diagnostics: List<Diagnostic>): String {
        if (diagnostics.isEmpty()) {
            return "[Local Static Review] No syntax, JSON, or style issues detected across the scanned workspace."
        }
        return buildString {
            appendLine("[Local Static Review — ${diagnostics.size} finding(s)]")
            diagnostics.take(20).forEach {
                appendLine("• [${it.severity}] ${it.relativePath}:${it.line} (${it.code}) — ${it.message}")
            }
        }.trimEnd()
    }

    fun localDraftTestSkeleton(path: String, content: String, language: LanguageId): String {
        val symbols = SymbolExtractor.extract(content, language).filter { it.kind.shortLabel == "F" }.take(6)
        val baseName = path.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Target" }
        return when (language) {
            LanguageId.PYTHON -> buildString {
                appendLine("[Local Test Template — Offline]")
                appendLine("def test_${baseName.lowercase()}_smoke():")
                if (symbols.isEmpty()) {
                    appendLine("    assert True")
                } else {
                    symbols.forEach { appendLine("    # TODO: verify ${it.name}()") }
                    appendLine("    assert True")
                }
            }.trimEnd()
            else -> buildString {
                appendLine("[Local Test Template — Offline]")
                appendLine("class ${baseName}Test {")
                if (symbols.isEmpty()) {
                    appendLine("    fun testSmoke() {\n        check(true)\n    }")
                } else {
                    symbols.forEach {
                        appendLine("    fun test_${it.name}() {\n        // TODO: assert expected behavior for ${it.name}\n    }")
                    }
                }
                appendLine("}")
            }.trimEnd()
        }
    }

    fun localSummarizeDiff(path: String, diffLines: List<DiffLine>): String {
        val added = diffLines.count { it.kind == DiffLineKind.ADDED }
        val removed = diffLines.count { it.kind == DiffLineKind.REMOVED }
        return buildString {
            appendLine("[Local Diff Summary — Offline]")
            appendLine("File: $path")
            appendLine("Changes: +$added added, -$removed removed")
            val sample = diffLines.filter { it.kind != DiffLineKind.CONTEXT }.take(8)
            if (sample.isEmpty()) {
                appendLine("Working buffer matches HEAD snapshot.")
            } else {
                sample.forEach {
                    val mark = if (it.kind == DiffLineKind.ADDED) "+" else "-"
                    appendLine("  $mark ${it.text.take(80)}")
                }
            }
        }.trimEnd()
    }
}
