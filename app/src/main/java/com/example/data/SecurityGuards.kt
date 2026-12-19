package com.example.data

import java.io.File
import java.net.URI

object SecurityGuards {

    private val secretPatterns = listOf(
        Regex("(?i)(bearer\\s+)[A-Za-z0-9._~+/=-]{12,}") to "$1[REDACTED]",
        Regex("\\bsk-[A-Za-z0-9_-]{16,}\\b") to "sk-[REDACTED]",
        Regex("\\bghp_[A-Za-z0-9]{16,}\\b") to "ghp_[REDACTED]",
        Regex("\\bAIza[0-9A-Za-z_-]{20,}\\b") to "AIza[REDACTED]",
    )

    fun resolveContainedPath(root: File, relativePath: String): File {
        require(!relativePath.contains('\u0000')) { "Null byte rejected in path" }
        val cleaned = relativePath.trimStart('/', '\\')
        val candidate = File(root, cleaned).canonicalFile
        val rootCanon = root.canonicalFile
        require(candidate.path == rootCanon.path || candidate.path.startsWith(rootCanon.path + File.separator)) {
            "Path escapes root directory: $relativePath"
        }
        return candidate
    }

    fun validateZipEntry(targetDir: File, entryName: String): File {
        require(!entryName.contains('\u0000')) { "Null byte in zip entry" }
        val normalized = entryName.replace('\\', '/')
        require(!normalized.startsWith("/") && !normalized.startsWith("..")) {
            "Unsafe zip entry path: $entryName"
        }
        return resolveContainedPath(targetDir, normalized)
    }

    fun redactSecrets(text: String): String {
        var out = text
        for ((regex, replacement) in secretPatterns) {
            out = regex.replace(out, replacement)
        }
        return out
    }

    fun isSafeHttpUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        return (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
    }
}
