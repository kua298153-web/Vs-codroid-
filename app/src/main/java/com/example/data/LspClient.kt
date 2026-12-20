package com.example.data

import java.nio.charset.StandardCharsets

data class LspServerDescriptor(
    val language: String,
    val serverName: String,
    val binary: String,
    val installed: Boolean,
    val path: String = "",
    val modeLabel: String = if (installed) "Binary found" else "Not installed (heuristic mode active)",
)

/**
 * Genuine JSON-RPC 2.0 Content-Length framing codec for Language Server Protocol (LSP)
 * and honest device probe for external language servers.
 */
object LspClient {

    private val knownServers = listOf(
        Triple("Python", "Pyright", "pyright-langserver"),
        Triple("Python", "Pylsp", "pylsp"),
        Triple("TypeScript/JS", "tsserver LSP", "typescript-language-server"),
        Triple("Kotlin", "Kotlin LSP", "kotlin-language-server"),
        Triple("Java", "Eclipse JDT LS", "jdtls"),
        Triple("Rust", "rust-analyzer", "rust-analyzer"),
        Triple("Go", "gopls", "gopls"),
        Triple("C/C++", "clangd", "clangd"),
        Triple("JSON", "vscode-json-ls", "vscode-json-language-server"),
    )

    fun encodeFrame(jsonPayload: String): ByteArray {
        val body = jsonPayload.toByteArray(StandardCharsets.UTF_8)
        val header = "Content-Length: ${body.size}\r\n\r\n".toByteArray(StandardCharsets.US_ASCII)
        return header + body
    }

    /**
     * Decodes zero or more complete LSP JSON-RPC frames from a raw byte buffer.
     * Returns (decodedJsonPayloads, remainingIncompleteBytes).
     */
    fun decodeFrames(buffer: ByteArray): Pair<List<String>, ByteArray> {
        val payloads = mutableListOf<String>()
        var offset = 0
        while (offset < buffer.size) {
            val headerEnd = indexOfHeaderTerminator(buffer, offset)
            if (headerEnd < 0) break
            val headerText = String(buffer, offset, headerEnd - offset, StandardCharsets.US_ASCII)
            val contentLength = Regex("(?i)Content-Length:\\s*(\\d+)").find(headerText)?.groupValues?.get(1)?.toIntOrNull()
                ?: break
            val bodyStart = headerEnd + 4
            if (bodyStart + contentLength > buffer.size) break
            val body = String(buffer, bodyStart, contentLength, StandardCharsets.UTF_8)
            payloads.add(body)
            offset = bodyStart + contentLength
        }
        val remaining = if (offset >= buffer.size) ByteArray(0) else buffer.copyOfRange(offset, buffer.size)
        return payloads to remaining
    }

    private fun indexOfHeaderTerminator(bytes: ByteArray, start: Int): Int {
        for (i in start..(bytes.size - 4)) {
            if (bytes[i] == '\r'.code.toByte() &&
                bytes[i + 1] == '\n'.code.toByte() &&
                bytes[i + 2] == '\r'.code.toByte() &&
                bytes[i + 3] == '\n'.code.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    fun probeInstalledServers(): List<LspServerDescriptor> {
        return knownServers.map { (lang, name, bin) ->
            val found = ToolchainManager.findBinary(bin)
            LspServerDescriptor(
                language = lang,
                serverName = name,
                binary = bin,
                installed = found != null,
                path = found.orEmpty(),
            )
        }
    }
}
