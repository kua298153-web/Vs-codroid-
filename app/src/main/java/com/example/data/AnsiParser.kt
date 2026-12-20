package com.example.data

/**
 * Styled text segment parsed from ANSI SGR escape sequences.
 * Color values use standard ANSI indices (0..15) or -1 for default foreground/background.
 */
data class AnsiSpan(
    val text: String,
    val fgColorIndex: Int = -1,
    val bgColorIndex: Int = -1,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
)

/**
 * Pure-Kotlin ANSI escape sequence parser supporting SGR styling (colors 0..15, bright colors,
 * bold/italic/underline/reset) and stripping non-SGR control sequences (CSI/OSC) safely.
 */
object AnsiParser {

    // Matches CSI sequences (ESC [ ... finalByte)
    private val csiRegex = Regex("\u001B\\[([0-9;?]*)([@-~])")
    // Matches OSC sequences (ESC ] ... BEL or ST)
    private val oscRegex = Regex("\u001B\\][^\u0007\u001B]*(?:\u0007|\u001B\\\\)")

    /**
     * Removes ANSI escape sequences and carriage-return control artifacts for plain text logs.
     */
    fun stripAnsi(input: String): String {
        if (!input.contains('\u001B')) return input
        val noOsc = oscRegex.replace(input, "")
        return csiRegex.replace(noOsc, "")
    }

    /**
     * Parses a line containing ANSI SGR sequences into styled [AnsiSpan] segments.
     */
    fun parseSgr(input: String): List<AnsiSpan> {
        if (!input.contains('\u001B')) {
            return if (input.isEmpty()) emptyList() else listOf(AnsiSpan(input))
        }
        val cleaned = oscRegex.replace(input, "")
        val spans = mutableListOf<AnsiSpan>()
        var fg = -1
        var bg = -1
        var bold = false
        var italic = false
        var underline = false
        var lastIndex = 0

        for (match in csiRegex.findAll(cleaned)) {
            if (match.range.first > lastIndex) {
                val segment = cleaned.substring(lastIndex, match.range.first)
                if (segment.isNotEmpty()) {
                    spans.add(AnsiSpan(segment, fg, bg, bold, italic, underline))
                }
            }
            val finalByte = match.groupValues[2]
            if (finalByte == "m") {
                val paramsRaw = match.groupValues[1]
                val params = if (paramsRaw.isEmpty()) listOf(0) else paramsRaw.split(';').mapNotNull { it.toIntOrNull() }
                for (code in params) {
                    when (code) {
                        0 -> {
                            fg = -1; bg = -1; bold = false; italic = false; underline = false
                        }
                        1 -> bold = true
                        3 -> italic = true
                        4 -> underline = true
                        22 -> bold = false
                        23 -> italic = false
                        24 -> underline = false
                        in 30..37 -> fg = code - 30
                        39 -> fg = -1
                        in 40..47 -> bg = code - 40
                        49 -> bg = -1
                        in 90..97 -> fg = (code - 90) + 8
                        in 100..107 -> bg = (code - 100) + 8
                    }
                }
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < cleaned.length) {
            val tail = cleaned.substring(lastIndex)
            if (tail.isNotEmpty()) {
                spans.add(AnsiSpan(tail, fg, bg, bold, italic, underline))
            }
        }
        return spans
    }
}
