package com.example.data

import com.example.model.LanguageId
import org.json.JSONArray
import org.json.JSONObject

object CodeFormatter {

    fun format(content: String, language: LanguageId, tabSize: Int = 4): String {
        val spaces = " ".repeat(tabSize.coerceIn(2, 8))
        return when (language) {
            LanguageId.JSON -> formatJson(content, tabSize.coerceIn(2, 4))
            LanguageId.KOTLIN, LanguageId.JAVA, LanguageId.JAVASCRIPT, LanguageId.TYPESCRIPT,
            LanguageId.C_CPP, LanguageId.GO, LanguageId.RUST, LanguageId.CSS -> formatBraceLanguage(content, spaces)
            else -> trimTrailingWhitespace(content)
        }
    }

    fun trimTrailingWhitespace(content: String): String =
        content.split('\n').joinToString("\n") { it.trimEnd(' ', '\t') }

    private fun formatJson(content: String, indent: Int): String {
        val trimmed = content.trim()
        return runCatching {
            if (trimmed.startsWith("[")) {
                JSONArray(trimmed).toString(indent)
            } else {
                JSONObject(trimmed).toString(indent)
            }
        }.getOrElse { trimTrailingWhitespace(content) }
    }

    private fun formatBraceLanguage(content: String, indentUnit: String): String {
        val out = mutableListOf<String>()
        var depth = 0
        for (rawLine in content.split('\n')) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                out.add("")
                continue
            }
            val startsWithClosing = trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")
            val effectiveDepth = if (startsWithClosing) (depth - 1).coerceAtLeast(0) else depth
            out.add(indentUnit.repeat(effectiveDepth) + trimmed)
            val opens = trimmed.count { it == '{' }
            val closes = trimmed.count { it == '}' }
            depth = (depth + opens - closes).coerceAtLeast(0)
        }
        return out.joinToString("\n")
    }
}
