package com.example.data

import android.os.Build
import java.io.File
import java.util.concurrent.TimeUnit

data class ToolchainStatus(
    val name: String,
    val command: String,
    val installed: Boolean,
    val path: String = "",
    val detail: String = "",
)

data class DeviceEnvironmentReport(
    val abis: String,
    val androidApi: Int,
    val maxHeapMb: Long,
    val freeStorageMb: Long,
    val tools: List<ToolchainStatus>,
)

object ToolchainManager {

    private val probedTools = listOf(
        "Android Shell" to "sh",
        "Git" to "git",
        "Python 3" to "python3",
        "Node.js" to "node",
        "npm" to "npm",
        "Java" to "java",
        "Clang / C++" to "clang",
        "GCC" to "gcc",
        "Rust" to "rustc",
        "Go" to "go",
        "curl" to "curl",
        "awk" to "awk",
        "sed" to "sed",
        "tar" to "tar",
        "gzip" to "gzip",
        "unzip" to "unzip",
    )

    fun probe(filesDir: File?): DeviceEnvironmentReport {
        val abis = runCatching { Build.SUPPORTED_ABIS.joinToString(", ") }.getOrDefault("unknown")
        val api = runCatching { Build.VERSION.SDK_INT }.getOrDefault(0)
        val maxHeapMb = Runtime.getRuntime().maxMemory() / (1024L * 1024L)
        val freeStorageMb = (filesDir?.usableSpace ?: 0L) / (1024L * 1024L)

        val statuses = probedTools.map { (display, bin) ->
            val foundPath = findBinary(bin)
            ToolchainStatus(
                name = display,
                command = bin,
                installed = foundPath != null,
                path = foundPath.orEmpty(),
                detail = if (foundPath != null) "Available on device" else "Not bundled / not in PATH",
            )
        }
        return DeviceEnvironmentReport(
            abis = abis,
            androidApi = api,
            maxHeapMb = maxHeapMb,
            freeStorageMb = freeStorageMb,
            tools = statuses,
        )
    }

    fun findBinary(name: String): String? {
        val candidateDirs = listOf("/system/bin", "/system/xbin", "/vendor/bin", "/usr/bin", "/bin")
        for (dir in candidateDirs) {
            val f = File(dir, name)
            if (f.exists() && f.canExecute()) return f.absolutePath
        }
        return runCatching {
            val p = ProcessBuilder("/system/bin/sh", "-c", "command -v ${name.replace(Regex("[^a-zA-Z0-9._-]"), "")}")
                .redirectErrorStream(true)
                .start()
            val ok = ProcessCompat.waitFor(p, 2, TimeUnit.SECONDS)
            if (!ok) {
                ProcessCompat.destroyForcibly(p)
                return@runCatching null
            }
            val out = p.inputStream.bufferedReader().use { it.readText().trim() }
            if (p.exitValue() == 0 && out.isNotBlank()) out.lineSequence().firstOrNull() else null
        }.getOrNull()
    }
}
