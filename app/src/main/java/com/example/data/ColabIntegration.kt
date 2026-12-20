package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ColabGitHubRef(
    val owner: String,
    val repo: String,
    val branch: String,
    val path: String,
)

data class ColabCapability(
    val name: String,
    val mode: String, // "NATIVE" | "BROWSER" | "PROBED" | "EXTERNAL"
    val detail: String,
)

/**
 * Validated Google Colab workflow integration.
 * Strictly avoids embedded WebView login, undocumented endpoints, or hardcoded OAuth secrets.
 */
object ColabIntegration {

    const val COLAB_HOME_URL = "https://colab.research.google.com/"
    const val COLAB_NEW_NOTEBOOK_URL = "https://colab.research.google.com/#create=true"
    const val COLAB_DRIVE_URL = "https://drive.google.com/drive/my-drive"

    private val safeSegmentRegex = Regex("^[A-Za-z0-9._-]+$")
    private const val MAX_FETCH_BYTES = 2 * 1024 * 1024L // 2 MB

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val capabilityMatrix: List<ColabCapability> = listOf(
        ColabCapability("Native .ipynb editing", "NATIVE", "Full nbformat v4.5+ lossless round-trip editing offline."),
        ColabCapability("GitHub Colab URLs", "BROWSER", "Validated owner/repo/branch/path launcher into external browser."),
        ColabCapability("Public GitHub import", "NATIVE", "HTTPS fetch (2 MB cap) into local workspace."),
        ColabCapability("Local Python kernel", "PROBED", "Runs only if a real python3 binary exists on device."),
        ColabCapability("Colab CLI / MCP remote", "EXTERNAL", "Official google-colab-cli / colab-mcp target desktop Linux/macOS (or audited Termux setup). Not embedded in APK."),
    )

    fun validateRef(ref: ColabGitHubRef): Result<ColabGitHubRef> = runCatching {
        val owner = ref.owner.trim()
        val repo = ref.repo.trim()
        val branch = ref.branch.trim()
        val path = ref.path.trim().trimStart('/').replace('\\', '/')

        require(safeSegmentRegex.matches(owner)) { "Invalid GitHub owner name." }
        require(safeSegmentRegex.matches(repo)) { "Invalid GitHub repository name." }
        require(branch.isNotBlank() && !branch.contains("..") && !branch.contains(' ')) { "Invalid branch name." }
        require(path.isNotBlank() && !path.contains("..") && !path.startsWith("/")) { "Invalid notebook path." }
        require(path.lowercase().endsWith(".ipynb")) { "Path must end with .ipynb" }
        ColabGitHubRef(owner, repo, branch, path)
    }

    fun buildColabGitHubUrl(ref: ColabGitHubRef): Result<String> = validateRef(ref).map { clean ->
        val encodedBranch = clean.branch.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val encodedPath = clean.path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        "https://colab.research.google.com/github/${clean.owner}/${clean.repo}/blob/$encodedBranch/$encodedPath"
    }

    fun buildRawGitHubUrl(ref: ColabGitHubRef): Result<String> = validateRef(ref).map { clean ->
        val encodedBranch = clean.branch.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        val encodedPath = clean.path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
        "https://raw.githubusercontent.com/${clean.owner}/${clean.repo}/$encodedBranch/$encodedPath"
    }

    suspend fun fetchPublicGitHubNotebook(ref: ColabGitHubRef): Result<String> = withContext(Dispatchers.IO) {
        val url = buildRawGitHubUrl(ref).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json, text/plain")
                .build()
            httpClient.newCall(request).execute().use { response ->
                require(response.isSuccessful) { "GitHub returned HTTP ${response.code}" }
                val body = response.body ?: error("Empty response body")
                val len = body.contentLength()
                require(len <= MAX_FETCH_BYTES) { "Notebook exceeds 2 MB download limit." }
                val text = body.string()
                require(text.toByteArray(Charsets.UTF_8).size <= MAX_FETCH_BYTES) { "Notebook exceeds 2 MB limit." }
                // Validate JSON nbformat structure before saving
                NotebookEngine.parse(text).getOrThrow()
                text
            }
        }
    }

    fun openExternalBrowser(context: Context, url: String): Boolean {
        if (!SecurityGuards.isSafeHttpUrl(url)) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
