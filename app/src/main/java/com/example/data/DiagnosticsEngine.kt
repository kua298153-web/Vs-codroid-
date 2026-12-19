package com.example.data

import com.example.model.Diagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.LanguageId
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object DiagnosticsEngine {

    fun analyzeFile(relativePath: String, content: String, language: LanguageId): List<Diagnostic> {
        val issues = mutableListOf<Diagnostic>()
        val lines = content.split('\n')

        // 1. Real JSON validation
        if (language == LanguageId.JSON && content.isNotBlank()) {
            try {
                val trimmed = content.trim()
                if (trimmed.startsWith("[")) {
                    JSONArray(trimmed)
                } else {
                    JSONObject(trimmed)
                }
            } catch (e: JSONException) {
                val msg = e.message ?: "Invalid JSON syntax"
                val lineHint = Regex("line\\s+(\\d+)", RegexOption.IGNORE_CASE)
                    .find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
                issues.add(
                    Diagnostic(
                        relativePath = relativePath,
                        line = lineHint.coerceIn(1, lines.size.coerceAtLeast(1)),
                        col = 1,
                        severity = DiagnosticSeverity.ERROR,
                        message = msg,
                        code = "JSON001",
                        quickFixLabel = "Format JSON",
                    )
                )
            }
        }

        // 2. Bracket balance check for code languages
        if (language in setOf(
                LanguageId.KOTLIN, LanguageId.JAVA, LanguageId.JAVASCRIPT, LanguageId.TYPESCRIPT,
                LanguageId.C_CPP, LanguageId.GO, LanguageId.RUST, LanguageId.CSS, LanguageId.JSON,
            )
        ) {
            checkBrackets(relativePath, content, issues)
        }

        // 3. Per-line checks (TODO/FIXME, trailing whitespace, overly long lines)
        var trailingWhitespaceCount = 0
        lines.forEachIndexed { idx, line ->
            val lineNo = idx + 1
            if (line.contains("TODO") || line.contains("FIXME")) {
                val marker = if (line.contains("FIXME")) "FIXME" else "TODO"
                val col = line.indexOf(marker) + 1
                issues.add(
                    Diagnostic(
                        relativePath = relativePath,
                        line = lineNo,
                        col = col,
                        severity = if (marker == "FIXME") DiagnosticSeverity.WARNING else DiagnosticSeverity.INFO,
                        message = "$marker comment found",
                        code = if (marker == "FIXME") "NOTE002" else "NOTE001",
                    )
                )
            }
            if (line.endsWith(" ") || line.endsWith("\t")) {
                trailingWhitespaceCount++
                if (trailingWhitespaceCount <= 3) {
                    issues.add(
                        Diagnostic(
                            relativePath = relativePath,
                            line = lineNo,
                            col = line.length,
                            severity = DiagnosticSeverity.INFO,
                            message = "Trailing whitespace",
                            code = "STYLE001",
                            quickFixLabel = "Trim trailing whitespace",
                        )
                    )
                }
            }
            if (line.length > 140 && language != LanguageId.MARKDOWN) {
                issues.add(
                    Diagnostic(
                        relativePath = relativePath,
                        line = lineNo,
                        col = 141,
                        severity = DiagnosticSeverity.INFO,
                        message = "Line exceeds 140 chars (${line.length})",
                        code = "STYLE002",
                    )
                )
            }
        }

        return issues
    }

    private fun checkBrackets(
        relativePath: String,
        content: String,
        issues: MutableList<Diagnostic>,
    ) {
        data class OpenBracket(val char: Char, val line: Int, val col: Int)
        val stack = ArrayDeque<OpenBracket>()
        var line = 1
        var col = 1
        var inString: Char? = null
        var inLineComment = false
        var inBlockComment = false
        var i = 0
        while (i < content.length) {
            val ch = content[i]
            if (ch == '\n') {
                line++
                col = 1
                inLineComment = false
                i++
                continue
            }
            if (inLineComment) {
                i++
                col++
                continue
            }
            if (inBlockComment) {
                if (ch == '*' && i + 1 < content.length && content[i + 1] == '/') {
                    inBlockComment = false
                    i += 2
                    col += 2
                    continue
                }
                i++
                col++
                continue
            }
            if (inString != null) {
                if (ch == '\\' && i + 1 < content.length) {
                    i += 2
                    col += 2
                    continue
                }
                if (ch == inString) inString = null
                i++
                col++
                continue
            }
            if (ch == '/' && i + 1 < content.length && content[i + 1] == '/') {
                inLineComment = true
                i += 2
                col += 2
                continue
            }
            if (ch == '/' && i + 1 < content.length && content[i + 1] == '*') {
                inBlockComment = true
                i += 2
                col += 2
                continue
            }
            if (ch == '"' || ch == '\'') {
                inString = ch
                i++
                col++
                continue
            }
            when (ch) {
                '(', '{', '[' -> stack.addLast(OpenBracket(ch, line, col))
                ')', '}', ']' -> {
                    val expected = when (ch) {
                        ')' -> '('
                        '}' -> '{'
                        else -> '['
                    }
                    val last = stack.lastOrNull()
                    if (last == null || last.char != expected) {
                        issues.add(
                            Diagnostic(
                                relativePath = relativePath,
                                line = line,
                                col = col,
                                severity = DiagnosticSeverity.ERROR,
                                message = "Unmatched '$ch'",
                                code = "SYN001",
                            )
                        )
                        if (last != null) stack.removeLast()
                    } else {
                        stack.removeLast()
                    }
                }
            }
            i++
            col++
        }
        while (stack.isNotEmpty()) {
            val unclosed = stack.removeLast()
            issues.add(
                Diagnostic(
                    relativePath = relativePath,
                    line = unclosed.line,
                    col = unclosed.col,
                    severity = DiagnosticSeverity.ERROR,
                    message = "Unclosed '${unclosed.char}'",
                    code = "SYN002",
                )
            )
        }
    }
}
