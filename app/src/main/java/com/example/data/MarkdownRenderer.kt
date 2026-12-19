package com.example.data

object MarkdownRenderer {

    fun toSafeHtml(markdown: String, isDark: Boolean): String {
        val bg = if (isDark) "#0E131B" else "#FFFFFF"
        val fg = if (isDark) "#E6EDF3" else "#1F2328"
        val muted = if (isDark) "#9FB0C7" else "#57606A"
        val codeBg = if (isDark) "#161B22" else "#F6F8FA"
        val border = if (isDark) "#30363D" else "#D0D7DE"
        val accent = if (isDark) "#38BDF8" else "#0969DA"

        val body = StringBuilder()
        var inCodeBlock = false
        var inList = false

        for (rawLine in markdown.split('\n')) {
            val escaped = escapeHtml(rawLine)
            if (rawLine.trimStart().startsWith("```")) {
                if (inList) {
                    body.append("</ul>")
                    inList = false
                }
                if (inCodeBlock) {
                    body.append("</code></pre>")
                } else {
                    body.append("<pre><code>")
                }
                inCodeBlock = !inCodeBlock
                continue
            }
            if (inCodeBlock) {
                body.append(escaped).append('\n')
                continue
            }
            val trimmed = escaped.trim()
            when {
                trimmed.isEmpty() -> {
                    if (inList) {
                        body.append("</ul>")
                        inList = false
                    }
                    body.append("<div style=\"height:8px\"></div>")
                }
                trimmed.startsWith("### ") -> body.append("<h3>").append(inlineFormat(trimmed.removePrefix("### "))).append("</h3>")
                trimmed.startsWith("## ") -> body.append("<h2>").append(inlineFormat(trimmed.removePrefix("## "))).append("</h2>")
                trimmed.startsWith("# ") -> body.append("<h1>").append(inlineFormat(trimmed.removePrefix("# "))).append("</h1>")
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    if (!inList) {
                        body.append("<ul>")
                        inList = true
                    }
                    body.append("<li>").append(inlineFormat(trimmed.drop(2))).append("</li>")
                }
                trimmed.startsWith("&gt; ") -> body.append("<blockquote>").append(inlineFormat(trimmed.removePrefix("&gt; "))).append("</blockquote>")
                trimmed == "---" -> body.append("<hr/>")
                else -> body.append("<p>").append(inlineFormat(trimmed)).append("</p>")
            }
        }
        if (inList) body.append("</ul>")
        if (inCodeBlock) body.append("</code></pre>")

        return """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <style>
              body { background: $bg; color: $fg; font-family: sans-serif; padding: 16px; line-height: 1.55; margin: 0; font-size: 14px; }
              h1, h2, h3 { border-bottom: 1px solid $border; padding-bottom: 6px; margin-top: 20px; }
              code { background: $codeBg; padding: 2px 6px; border-radius: 4px; font-family: monospace; font-size: 12.5px; }
              pre { background: $codeBg; border: 1px solid $border; padding: 12px; border-radius: 8px; overflow-x: auto; }
              pre code { padding: 0; background: transparent; }
              blockquote { border-left: 3px solid $accent; margin: 12px 0; padding: 4px 12px; color: $muted; }
              hr { border: none; border-top: 1px solid $border; margin: 16px 0; }
              a { color: $accent; }
              ul { padding-left: 20px; }
            </style>
            </head>
            <body>$body</body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private fun inlineFormat(input: String): String =
        input
            .replace(Regex("`([^`]+)`"), "<code>$1</code>")
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "<strong>$1</strong>")
            .replace(Regex("\\*([^*]+)\\*"), "<em>$1</em>")
}
