package com.example.data

import kotlinx.coroutines.delay

interface AiRepository {
    val isLiveProviderEnabled: Boolean
    val statusNotice: String
    suspend fun ask(prompt: String, activeFileName: String?, activeFileContent: String?): String
}

/**
 * Placeholder implementation active because Firebase AI Logic setup was declined.
 * No API keys or direct Gemini REST endpoints are embedded.
 */
class PlaceholderAiRepository : AiRepository {
    override val isLiveProviderEnabled: Boolean = false
    override val statusNotice: String =
        "AI features require Firebase AI Logic. Showing clearly labeled sample responses because Firebase setup was declined."

    override suspend fun ask(
        prompt: String,
        activeFileName: String?,
        activeFileContent: String?,
    ): String {
        delay(300)
        val fileLabel = activeFileName ?: "no active file"
        val lineCount = activeFileContent?.split('\n')?.size ?: 0
        return buildString {
            appendLine("[Sample Placeholder Response — Firebase AI Logic Disabled]")
            appendLine()
            appendLine("Context received: `$fileLabel` ($lineCount lines)")
            appendLine("Prompt: \"$prompt\"")
            appendLine()
            appendLine("Suggested local checks you can run right now:")
            appendLine("• Open the Problems tab to inspect bracket balance, JSON syntax, and TODO/FIXME markers.")
            appendLine("• Use Command Palette → Format Document to clean indentation.")
            appendLine("• Enable Firebase AI Logic in AI Studio to connect live Gemini coding assistance.")
        }.trimEnd()
    }
}
