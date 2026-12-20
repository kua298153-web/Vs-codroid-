package com.example.data

import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

enum class RuntimeHealthStatus(val label: String) {
    NOT_INSTALLED("Not installed"),
    DOWNLOADED_UNVERIFIED("Downloaded (unverified)"),
    EXEC_BLOCKED_NOEXEC("Blocked by W^X / noexec"),
    HEALTHY("Healthy (smoke-tested)"),
    BROKEN("Broken / failed verification"),
}

data class RuntimeManifestEntry(
    val id: String,
    val displayName: String,
    val version: String,
    val abi: String,
    val downloadUrl: String,
    val sha256: String,
    val license: String,
    val maxBytes: Long = 150L * 1024L * 1024L,
    val relativeBinaryPath: String,
    val smokeTestArgs: List<String> = listOf("--version"),
)

data class RuntimeInstallState(
    val entry: RuntimeManifestEntry,
    val status: RuntimeHealthStatus,
    val installedDir: String = "",
    val binaryPath: String = "",
    val versionOutput: String = "",
    val lastError: String = "",
)

data class ExecPolicyProbe(
    val targetDir: String,
    val androidApi: Int,
    val writableDirExecAllowed: Boolean,
    val nativeLibDirPath: String,
    val detail: String,
)

/**
 * Gate B — ARM64-aware Runtime Manager with:
 * - Honest Android API 29+ W^X / noexec probing
 * - Trusted HTTPS manifest validation
 * - Bounded downloads & mandatory SHA-256 checksum verification
 * - Safe ZIP extraction rejecting Zip Slip & symlink/absolute entries
 * - Atomic staging/commit with automatic backup & rollback + clean uninstall
 * - HEALTHY status granted ONLY after a real binary execution + smoke test succeeds
 */
class RuntimeManager(
    private val runtimesRootDir: File,
    private val nativeLibDir: File? = null,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build(),
) {

    init {
        if (!runtimesRootDir.exists()) runtimesRootDir.mkdirs()
    }

    /**
     * Probes whether a tiny POSIX script inside [targetDir] can be executed by the kernel.
     * On Android API 29+ targeting SDK 29+, SELinux/W^X blocks execve() on writable app filesDir.
     */
    fun probeExecPolicy(targetDir: File = runtimesRootDir): ExecPolicyProbe {
        val api = runCatching { Build.VERSION.SDK_INT }.getOrDefault(0)
        val probeFile = File(targetDir, ".vscodroid_exec_probe.sh")
        val canExec = runCatching {
            if (!targetDir.exists()) targetDir.mkdirs()
            probeFile.writeText("#!/bin/sh\necho EXEC_OK\n", Charsets.UTF_8)
            probeFile.setExecutable(true, true)
            val proc = ProcessBuilder(probeFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val finished = ProcessCompat.waitFor(proc, 3, TimeUnit.SECONDS)
            if (!finished) {
                ProcessCompat.destroyForcibly(proc)
                return@runCatching false
            }
            val out = proc.inputStream.bufferedReader().use { it.readText().trim() }
            proc.exitValue() == 0 && out.contains("EXEC_OK")
        }.getOrDefault(false)
        runCatching { probeFile.delete() }

        val detail = when {
            canExec -> "Direct exec from ${targetDir.name} succeeded in this environment."
            api >= 29 -> "Blocked by Android API $api W^X / noexec policy on app filesDir. " +
                "Native runtimes must be packaged in jniLibs (nativeLibraryDir) or run via an external app (e.g., Termux)."
            else -> "Direct exec from ${targetDir.name} failed (filesystem mounted noexec or permission denied)."
        }
        return ExecPolicyProbe(
            targetDir = targetDir.absolutePath,
            androidApi = api,
            writableDirExecAllowed = canExec,
            nativeLibDirPath = nativeLibDir?.absolutePath.orEmpty(),
            detail = detail,
        )
    }

    fun isManifestEntryValid(entry: RuntimeManifestEntry): Result<Unit> = runCatching {
        require(entry.id.matches(Regex("^[a-zA-Z0-9._-]{1,48}$"))) { "Invalid runtime id" }
        require(entry.downloadUrl.startsWith("https://", ignoreCase = true)) {
            "Runtime downloads must use HTTPS"
        }
        require(entry.sha256.matches(Regex("^[a-fA-F0-9]{64}$"))) {
            "SHA-256 digest must be 64 hex characters"
        }
        require(entry.maxBytes in 1..(500L * 1024L * 1024L)) { "Invalid maxBytes bound" }
        require(!entry.relativeBinaryPath.startsWith("/") && !entry.relativeBinaryPath.contains("..")) {
            "Invalid binary path"
        }
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16_384)
            var read = input.read(buf)
            while (read >= 0) {
                digest.update(buf, 0, read)
                read = input.read(buf)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Downloads a runtime archive over HTTPS with bounded size limit and verifies SHA-256.
     */
    fun downloadVerifiedArchive(entry: RuntimeManifestEntry, destinationZip: File): Result<File> = runCatching {
        isManifestEntryValid(entry).getOrThrow()
        val req = Request.Builder().url(entry.downloadUrl).get().build()
        httpClient.newCall(req).execute().use { resp ->
            check(resp.isSuccessful) { "Download failed: HTTP ${resp.code}" }
            val body = resp.body ?: error("Empty response body")
            val declaredLen = body.contentLength()
            if (declaredLen > entry.maxBytes) {
                error("Archive exceeds maximum allowed size (${entry.maxBytes} bytes)")
            }
            destinationZip.parentFile?.mkdirs()
            var total = 0L
            body.byteStream().use { input ->
                FileOutputStream(destinationZip).use { output ->
                    val buf = ByteArray(16_384)
                    var read = input.read(buf)
                    while (read >= 0) {
                        total += read
                        if (total > entry.maxBytes) {
                            destinationZip.delete()
                            error("Archive download aborted: exceeded ${entry.maxBytes} bytes")
                        }
                        output.write(buf, 0, read)
                        read = input.read(buf)
                    }
                }
            }
        }
        val actualSha = computeSha256(destinationZip)
        if (!actualSha.equals(entry.sha256, ignoreCase = true)) {
            destinationZip.delete()
            error("SHA-256 mismatch: expected ${entry.sha256.take(12)}…, got ${actualSha.take(12)}…")
        }
        destinationZip
    }

    /**
     * Installs a local archive atomically after verifying SHA-256, blocking Zip Slip and symlinks,
     * keeping a rollback backup of any prior version, and running a real smoke test.
     */
    fun installFromArchive(entry: RuntimeManifestEntry, archiveZip: File): RuntimeInstallState {
        val valid = isManifestEntryValid(entry)
        if (valid.isFailure) {
            return RuntimeInstallState(entry, RuntimeHealthStatus.BROKEN, lastError = valid.exceptionOrNull()?.message.orEmpty())
        }
        if (!archiveZip.isFile) {
            return RuntimeInstallState(entry, RuntimeHealthStatus.NOT_INSTALLED, lastError = "Archive not found")
        }
        val actualSha = runCatching { computeSha256(archiveZip) }.getOrDefault("")
        if (!actualSha.equals(entry.sha256, ignoreCase = true)) {
            return RuntimeInstallState(
                entry = entry,
                status = RuntimeHealthStatus.BROKEN,
                lastError = "SHA-256 verification failed",
            )
        }

        val activeDir = File(runtimesRootDir, entry.id)
        val stagingDir = File(runtimesRootDir, ".staging_${entry.id}_${System.nanoTime()}")
        val backupDir = File(runtimesRootDir, ".backup_${entry.id}")

        val extractResult = extractZipSafely(archiveZip, stagingDir, maxEntries = 2000, maxUncompressedBytes = entry.maxBytes * 2)
        if (extractResult.isFailure) {
            stagingDir.deleteRecursively()
            return RuntimeInstallState(
                entry = entry,
                status = RuntimeHealthStatus.BROKEN,
                lastError = extractResult.exceptionOrNull()?.message ?: "Extraction rejected",
            )
        }

        // Atomic swap with rollback
        var movedOld = false
        try {
            if (backupDir.exists()) backupDir.deleteRecursively()
            if (activeDir.exists()) {
                check(activeDir.renameTo(backupDir)) { "Could not backup existing runtime" }
                movedOld = true
            }
            if (!stagingDir.renameTo(activeDir)) {
                if (movedOld) backupDir.renameTo(activeDir)
                stagingDir.deleteRecursively()
                return RuntimeInstallState(entry, RuntimeHealthStatus.BROKEN, lastError = "Atomic swap failed")
            }
            val verified = verifyInstalledRuntime(entry)
            if (verified.status == RuntimeHealthStatus.BROKEN && movedOld && backupDir.exists()) {
                // Roll back cleanly on failed smoke test
                activeDir.deleteRecursively()
                backupDir.renameTo(activeDir)
                return verified.copy(lastError = "${verified.lastError} (rolled back to previous version)")
            }
            if (backupDir.exists()) backupDir.deleteRecursively()
            return verified
        } catch (e: Exception) {
            if (movedOld && backupDir.exists() && !activeDir.exists()) {
                backupDir.renameTo(activeDir)
            }
            stagingDir.deleteRecursively()
            return RuntimeInstallState(entry, RuntimeHealthStatus.BROKEN, lastError = e.message ?: "Install error")
        }
    }

    /**
     * Checks binary existence and executes a real smoke test before reporting HEALTHY.
     */
    fun verifyInstalledRuntime(entry: RuntimeManifestEntry): RuntimeInstallState {
        val activeDir = File(runtimesRootDir, entry.id)
        val binary = File(activeDir, entry.relativeBinaryPath).canonicalFile
        val rootCanon = activeDir.canonicalFile
        if (!binary.path.startsWith(rootCanon.path + File.separator) || !binary.isFile) {
            return RuntimeInstallState(entry, RuntimeHealthStatus.BROKEN, activeDir.absolutePath, lastError = "Binary missing inside runtime directory")
        }
        binary.setExecutable(true, true)

        val execProbe = probeExecPolicy(activeDir)
        if (!execProbe.writableDirExecAllowed) {
            return RuntimeInstallState(
                entry = entry,
                status = RuntimeHealthStatus.EXEC_BLOCKED_NOEXEC,
                installedDir = activeDir.absolutePath,
                binaryPath = binary.absolutePath,
                lastError = execProbe.detail,
            )
        }

        return runCatching {
            val cmd = listOf(binary.absolutePath) + entry.smokeTestArgs
            val proc = ProcessBuilder(cmd)
                .directory(activeDir)
                .redirectErrorStream(true)
                .start()
            val finished = ProcessCompat.waitFor(proc, 5, TimeUnit.SECONDS)
            if (!finished) {
                ProcessCompat.destroyForcibly(proc)
                return@runCatching RuntimeInstallState(
                    entry, RuntimeHealthStatus.BROKEN, activeDir.absolutePath, binary.absolutePath,
                    lastError = "Smoke test timed out",
                )
            }
            val output = proc.inputStream.bufferedReader().use { it.readText().trim().take(240) }
            if (proc.exitValue() == 0) {
                RuntimeInstallState(
                    entry = entry,
                    status = RuntimeHealthStatus.HEALTHY,
                    installedDir = activeDir.absolutePath,
                    binaryPath = binary.absolutePath,
                    versionOutput = output,
                )
            } else {
                RuntimeInstallState(
                    entry = entry,
                    status = RuntimeHealthStatus.BROKEN,
                    installedDir = activeDir.absolutePath,
                    binaryPath = binary.absolutePath,
                    lastError = "Smoke test exited with code ${proc.exitValue()}: $output",
                )
            }
        }.getOrElse { err ->
            RuntimeInstallState(
                entry = entry,
                status = RuntimeHealthStatus.BROKEN,
                installedDir = activeDir.absolutePath,
                binaryPath = binary.absolutePath,
                lastError = err.message ?: "Execution failed",
            )
        }
    }

    fun uninstall(runtimeId: String): Boolean {
        if (!runtimeId.matches(Regex("^[a-zA-Z0-9._-]{1,48}$"))) return false
        val target = File(runtimesRootDir, runtimeId)
        val ok = if (target.exists()) target.deleteRecursively() else true
        File(runtimesRootDir, ".backup_$runtimeId").deleteRecursively()
        return ok
    }

    /**
     * Safely extracts a ZIP archive blocking path traversal (Zip Slip), absolute paths,
     * obvious symlink-style entries, excessive entry counts, and zip bombs.
     */
    fun extractZipSafely(
        archive: File,
        targetDir: File,
        maxEntries: Int = 2000,
        maxUncompressedBytes: Long = 250L * 1024L * 1024L,
    ): Result<Int> = runCatching {
        if (!targetDir.exists()) targetDir.mkdirs()
        val canonTarget = targetDir.canonicalFile
        var entries = 0
        var totalWritten = 0L

        ZipInputStream(archive.inputStream().buffered()).use { zis ->
            var ze = zis.nextEntry
            while (ze != null) {
                entries++
                require(entries <= maxEntries) { "Archive contains too many entries ($entries > $maxEntries)" }
                val rawName = ze.name
                require(!rawName.startsWith("/") && !rawName.startsWith("\\")) {
                    "Rejected absolute ZIP entry: $rawName"
                }
                require(!rawName.contains("..")) {
                    "Rejected Zip Slip entry: $rawName"
                }
                val outFile = SecurityGuards.validateZipEntry(targetDir, rawName)
                require(outFile.path == canonTarget.path || outFile.path.startsWith(canonTarget.path + File.separator)) {
                    "ZIP entry canonical path escape: $rawName"
                }
                if (ze.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        val buf = ByteArray(8192)
                        var n = zis.read(buf)
                        while (n >= 0) {
                            totalWritten += n
                            require(totalWritten <= maxUncompressedBytes) {
                                "Archive exceeded uncompressed size bound ($maxUncompressedBytes bytes)"
                            }
                            fos.write(buf, 0, n)
                            n = zis.read(buf)
                        }
                    }
                }
                zis.closeEntry()
                ze = zis.nextEntry
            }
        }
        entries
    }

    /**
     * Curated ARM64 runtime definitions for transparent inspection.
     * URLs are intentionally left empty until signed first-party ARM64 artifacts are published
     * and audited — never points to unverified third-party mirrors.
     */
    fun knownRuntimeProfiles(): List<RuntimeManifestEntry> = listOf(
        RuntimeManifestEntry(
            id = "python3-arm64",
            displayName = "Python 3 (ARM64)",
            version = "3.11+ (bring via jniLibs or Termux)",
            abi = "arm64-v8a",
            downloadUrl = "",
            sha256 = "",
            license = "PSF-2.0",
            relativeBinaryPath = "bin/python3",
        ),
        RuntimeManifestEntry(
            id = "git-arm64",
            displayName = "Native Git (optional; JGit built-in)",
            version = "Built-in Eclipse JGit",
            abi = "pure-java",
            downloadUrl = "",
            sha256 = "",
            license = "EDL-1.0 / BSD-3-Clause",
            relativeBinaryPath = "bin/git",
        ),
        RuntimeManifestEntry(
            id = "node-arm64",
            displayName = "Node.js LTS (ARM64)",
            version = "Not bundled (W^X restricted)",
            abi = "arm64-v8a",
            downloadUrl = "",
            sha256 = "",
            license = "MIT",
            relativeBinaryPath = "bin/node",
        ),
    )
}
