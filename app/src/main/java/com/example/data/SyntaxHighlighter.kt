package com.example.data

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.example.model.LanguageId
import com.example.ui.theme.IdeSyntaxPalette

object SyntaxHighlighter {

    private val kotlinKeywords = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var", "const",
        "return", "if", "else", "when", "for", "while", "do", "break", "continue", "in",
        "is", "as", "try", "catch", "finally", "throw", "null", "true", "false", "this",
        "super", "override", "private", "public", "protected", "internal", "open", "abstract",
        "data", "sealed", "enum", "companion", "suspend", "inline", "lateinit", "by", "lazy",
    )

    private val javaKeywords = setOf(
        "package", "import", "class", "interface", "enum", "extends", "implements", "public",
        "private", "protected", "static", "final", "abstract", "void", "return", "if", "else",
        "switch", "case", "default", "for", "while", "do", "try", "catch", "finally", "throw",
        "throws", "new", "null", "true", "false", "this", "super", "int", "long", "boolean",
        "double", "float", "char", "byte", "short",
    )

    private val pythonKeywords = setOf(
        "def", "class", "import", "from", "as", "return", "if", "elif", "else", "for", "while",
        "break", "continue", "pass", "try", "except", "finally", "raise", "with", "yield",
        "lambda", "and", "or", "not", "in", "is", "None", "True", "False", "async", "await",
        "global", "nonlocal", "self",
    )

    private val jsKeywords = setOf(
        "import", "export", "from", "default", "function", "const", "let", "var", "return",
        "if", "else", "switch", "case", "for", "while", "do", "break", "continue", "class",
        "extends", "new", "this", "super", "try", "catch", "finally", "throw", "async", "await",
        "true", "false", "null", "undefined", "typeof", "instanceof", "interface", "type",
        "enum", "implements", "readonly", "public", "private", "protected",
    )

    private val cKeywords = setOf(
        "include", "define", "int", "long", "short", "char", "float", "double", "void", "bool",
        "struct", "class", "enum", "typedef", "const", "static", "extern", "return", "if",
        "else", "switch", "case", "for", "while", "do", "break", "continue", "sizeof", "nullptr",
        "NULL", "true", "false", "public", "private", "protected", "template", "namespace", "using",
        "auto", "virtual", "override",
    )

    private val goKeywords = setOf(
        "package", "import", "func", "type", "struct", "interface", "var", "const", "return",
        "if", "else", "switch", "case", "default", "for", "range", "go", "defer", "chan",
        "select", "map", "make", "new", "nil", "true", "false",
    )

    private val rustKeywords = setOf(
        "fn", "let", "mut", "const", "struct", "enum", "impl", "trait", "pub", "use", "mod",
        "match", "if", "else", "for", "while", "loop", "return", "break", "continue", "async",
        "await", "unsafe", "where", "Self", "self", "true", "false", "Some", "None", "Ok", "Err",
    )

    private val sqlKeywords = setOf(
        "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE",
        "CREATE", "TABLE", "DROP", "ALTER", "JOIN", "INNER", "LEFT", "RIGHT", "ON", "GROUP",
        "BY", "ORDER", "ASC", "DESC", "LIMIT", "AS", "AND", "OR", "NOT", "NULL", "PRIMARY",
        "KEY", "INDEX", "DISTINCT", "COUNT", "SUM", "AVG", "MAX", "MIN",
    )

    private val shellKeywords = setOf(
        "if", "then", "else", "elif", "fi", "for", "do", "done", "while", "case", "esac",
        "function", "return", "exit", "export", "local", "echo", "cd", "pwd", "ls", "cat",
        "mkdir", "rm", "cp", "mv", "grep", "find", "chmod", "git", "set", "source",
    )

    private fun keywordsFor(lang: LanguageId): Set<String> = when (lang) {
        LanguageId.KOTLIN -> kotlinKeywords
        LanguageId.JAVA -> javaKeywords
        LanguageId.PYTHON -> pythonKeywords
        LanguageId.JAVASCRIPT, LanguageId.TYPESCRIPT -> jsKeywords
        LanguageId.C_CPP -> cKeywords
        LanguageId.GO -> goKeywords
        LanguageId.RUST -> rustKeywords
        LanguageId.SQL -> sqlKeywords
        LanguageId.SHELL -> shellKeywords
        else -> emptySet()
    }

    fun highlight(text: String, language: LanguageId, palette: IdeSyntaxPalette): AnnotatedString {
        if (text.isEmpty() || language == LanguageId.PLAIN) {
            return AnnotatedString(text, SpanStyle(color = palette.plain))
        }
        val keywords = keywordsFor(language)
        val isSql = language == LanguageId.SQL
        val hashComments = language in setOf(LanguageId.PYTHON, LanguageId.SHELL, LanguageId.YAML)
        val slashComments = language !in setOf(
            LanguageId.PYTHON, LanguageId.SHELL, LanguageId.YAML,
            LanguageId.HTML, LanguageId.XML, LanguageId.MARKDOWN, LanguageId.SQL,
        )
        val dashComments = language == LanguageId.SQL
        val n = text.length

        return buildAnnotatedString {
            append(text)
            addStyle(SpanStyle(color = palette.plain), 0, n)

            var i = 0
            while (i < n) {
                val ch = text[i]

                // Line comment //
                if (slashComments && ch == '/' && i + 1 < n && text[i + 1] == '/') {
                    val end = text.indexOf('\n', i).let { if (it == -1) n else it }
                    addStyle(SpanStyle(color = palette.comment), i, end)
                    i = end
                    continue
                }

                // Block comment /* ... */
                if (slashComments && ch == '/' && i + 1 < n && text[i + 1] == '*') {
                    val end = text.indexOf("*/", i + 2).let { if (it == -1) n else it + 2 }
                    addStyle(SpanStyle(color = palette.comment), i, end)
                    i = end
                    continue
                }

                // SQL comment --
                if (dashComments && ch == '-' && i + 1 < n && text[i + 1] == '-') {
                    val end = text.indexOf('\n', i).let { if (it == -1) n else it }
                    addStyle(SpanStyle(color = palette.comment), i, end)
                    i = end
                    continue
                }

                // Hash comment # or Markdown heading
                if (hashComments && ch == '#') {
                    val end = text.indexOf('\n', i).let { if (it == -1) n else it }
                    addStyle(SpanStyle(color = palette.comment), i, end)
                    i = end
                    continue
                }

                if (language == LanguageId.MARKDOWN && ch == '#' && (i == 0 || text[i - 1] == '\n')) {
                    val end = text.indexOf('\n', i).let { if (it == -1) n else it }
                    addStyle(SpanStyle(color = palette.keyword), i, end)
                    i = end
                    continue
                }

                // HTML/XML comment <!-- ... -->
                if ((language == LanguageId.HTML || language == LanguageId.XML) &&
                    text.startsWith("<!--", i)
                ) {
                    val end = text.indexOf("-->", i + 4).let { if (it == -1) n else it + 3 }
                    addStyle(SpanStyle(color = palette.comment), i, end)
                    i = end
                    continue
                }

                // HTML/XML tag
                if ((language == LanguageId.HTML || language == LanguageId.XML) && ch == '<') {
                    var j = i + 1
                    while (j < n && text[j] != '>' && text[j] != ' ' && text[j] != '\n') j++
                    addStyle(SpanStyle(color = palette.keyword), i, j.coerceAtMost(n))
                    i = j
                    continue
                }

                // Annotations / decorators
                if (ch == '@' && language in setOf(LanguageId.KOTLIN, LanguageId.JAVA, LanguageId.PYTHON, LanguageId.TYPESCRIPT)) {
                    var j = i + 1
                    while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                    if (j > i + 1) {
                        addStyle(SpanStyle(color = palette.annotation), i, j)
                        i = j
                        continue
                    }
                }

                // Strings
                if (ch == '"' || ch == '\'' || (ch == '`' && language in setOf(LanguageId.JAVASCRIPT, LanguageId.TYPESCRIPT, LanguageId.MARKDOWN))) {
                    val quote = ch
                    var j = i + 1
                    while (j < n) {
                        val c = text[j]
                        if (c == '\\' && j + 1 < n) {
                            j += 2
                            continue
                        }
                        if (c == quote) {
                            j++
                            break
                        }
                        if (c == '\n' && quote != '`') break
                        j++
                    }
                    // JSON key detection ("key":)
                    val isJsonKey = language == LanguageId.JSON && run {
                        var k = j
                        while (k < n && text[k] == ' ') k++
                        k < n && text[k] == ':'
                    }
                    addStyle(
                        SpanStyle(color = if (isJsonKey) palette.type else palette.string),
                        i,
                        j.coerceAtMost(n),
                    )
                    i = j
                    continue
                }

                // Numbers
                if (ch.isDigit() && (i == 0 || !text[i - 1].isLetterOrDigit() && text[i - 1] != '_')) {
                    var j = i + 1
                    while (j < n && (text[j].isLetterOrDigit() || text[j] == '.' || text[j] == '_')) j++
                    addStyle(SpanStyle(color = palette.number), i, j)
                    i = j
                    continue
                }

                // Identifiers / keywords / types / function calls
                if (ch.isLetter() || ch == '_') {
                    var j = i + 1
                    while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                    val word = text.substring(i, j)
                    val lookupWord = if (isSql) word.uppercase() else word
                    when {
                        lookupWord in keywords -> {
                            addStyle(SpanStyle(color = palette.keyword), i, j)
                        }
                        word.length >= 2 && word[0].isUpperCase() && language !in setOf(LanguageId.MARKDOWN, LanguageId.SQL) -> {
                            addStyle(SpanStyle(color = palette.type), i, j)
                        }
                        j < n && text[j] == '(' && language != LanguageId.MARKDOWN -> {
                            addStyle(SpanStyle(color = palette.function), i, j)
                        }
                    }
                    i = j
                    continue
                }

                // YAML keys
                if (language == LanguageId.YAML && ch == ':' && (i + 1 == n || text[i + 1].isWhitespace())) {
                    val lineStart = text.lastIndexOf('\n', i - 1).let { if (it == -1) 0 else it + 1 }
                    addStyle(SpanStyle(color = palette.type), lineStart, i)
                }

                // Punctuation
                if (ch in "{}()[].,;:=+-*/<>!&|?") {
                    addStyle(SpanStyle(color = palette.punctuation), i, i + 1)
                }

                i++
            }
        }
    }
}
