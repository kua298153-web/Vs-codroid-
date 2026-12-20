package com.example.data

import android.util.Base64
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

data class RegexTestResult(
    val matches: List<String>,
    val error: String? = null,
)

/**
 * Pure-Kotlin offline developer utilities for Regex, Base64, URL encoding, and cryptographic digests.
 */
object DevUtilities {

    fun testRegex(pattern: String, input: String, ignoreCase: Boolean = false): RegexTestResult {
        if (pattern.isEmpty()) return RegexTestResult(emptyList())
        return runCatching {
            val opts = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
            val rx = Regex(pattern, opts)
            val found = rx.findAll(input).take(100).map { m ->
                val groups = if (m.groupValues.size > 1) " (groups: ${m.groupValues.drop(1).joinToString(", ")})" else ""
                "[${m.range.first}..${m.range.last}] \"${m.value}\"$groups"
            }.toList()
            RegexTestResult(found)
        }.getOrElse { err ->
            RegexTestResult(emptyList(), error = err.message ?: "Invalid regular expression")
        }
    }

    fun encodeBase64(text: String): String =
        Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    fun decodeBase64(encoded: String): Result<String> = runCatching {
        String(Base64.decode(encoded.trim(), Base64.DEFAULT), Charsets.UTF_8)
    }

    fun encodeUrl(text: String): String = URLEncoder.encode(text, "UTF-8")

    fun decodeUrl(text: String): Result<String> = runCatching {
        URLDecoder.decode(text, "UTF-8")
    }

    fun hashDigest(text: String, algorithm: String): String {
        val bytes = MessageDigest.getInstance(algorithm).digest(text.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun validateYamlBasic(yaml: String): List<String> {
        val issues = mutableListOf<String>()
        yaml.replace("\r\n", "\n").split('\n').forEachIndexed { idx, line ->
            if (line.contains('\t')) {
                issues.add("Line ${idx + 1}: tabs are invalid for indentation in YAML (use spaces).")
            }
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("-") && !trimmed.contains(":") && !line.startsWith("  ")) {
                issues.add("Line ${idx + 1}: expected 'key: value' mapping or list item.")
            }
        }
        return issues
    }
}
