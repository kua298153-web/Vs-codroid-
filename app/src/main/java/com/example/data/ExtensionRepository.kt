package com.example.data

import com.example.model.ExtensionCompat
import com.example.model.ExtensionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ExtensionSearchResponse(
    val items: List<ExtensionItem>,
    val sourceNote: String,
)

class ExtensionRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    fun curatedCatalog(): List<ExtensionItem> = listOf(
        ExtensionItem(
            id = "esbenp.prettier-vscode",
            name = "Prettier - Code formatter",
            namespace = "esbenp",
            version = "11.0.0",
            description = "Opinionated formatter for JS, TS, HTML, CSS, JSON, YAML, and Markdown.",
            source = "Open VSX",
            compatibility = ExtensionCompat.WORKS_NATIVE,
            installed = true,
            enabled = true,
            downloadCount = 48_000_000,
            note = "Pure JavaScript extension; works on mobile hosts.",
        ),
        ExtensionItem(
            id = "dbaeumer.vscode-eslint",
            name = "ESLint",
            namespace = "dbaeumer",
            version = "3.0.10",
            description = "Integrates ESLint JavaScript and TypeScript linting into the workbench.",
            source = "Open VSX",
            compatibility = ExtensionCompat.NODE_REQUIRED,
            installed = true,
            enabled = true,
            downloadCount = 34_000_000,
            note = "Requires Node.js runtime in upstream VSCodroid hybrid mode.",
        ),
        ExtensionItem(
            id = "PKief.material-icon-theme",
            name = "Material Icon Theme",
            namespace = "PKief",
            version = "5.15.0",
            description = "Crisp Material file and folder icons for project explorers.",
            source = "Open VSX",
            compatibility = ExtensionCompat.WORKS_NATIVE,
            installed = true,
            enabled = true,
            downloadCount = 26_000_000,
            note = "Static icon theme; zero native dependencies.",
        ),
        ExtensionItem(
            id = "enkia.tokyo-night",
            name = "Tokyo Night",
            namespace = "enkia",
            version = "1.0.9",
            description = "Clean dark theme inspired by Tokyo lights at night.",
            source = "Open VSX",
            compatibility = ExtensionCompat.WORKS_NATIVE,
            installed = true,
            enabled = true,
            downloadCount = 12_000_000,
            note = "Built-in theme palette included natively in VSCodroid.",
        ),
        ExtensionItem(
            id = "eamodio.gitlens",
            name = "GitLens — Git supercharged",
            namespace = "eamodio",
            version = "15.6.2",
            description = "Blame annotations, commit graph, and repository history insights.",
            source = "Open VSX",
            compatibility = ExtensionCompat.ANDROID_ADAPTATION,
            downloadCount = 32_000_000,
            note = "Requires native ARM64 git binary on PATH for full blame support.",
        ),
        ExtensionItem(
            id = "ms-python.python",
            name = "Python",
            namespace = "ms-python",
            version = "2024.20.0",
            description = "Python language support, debugging, linting, and virtual environments.",
            source = "Open VSX",
            compatibility = ExtensionCompat.NODE_REQUIRED,
            downloadCount = 130_000_000,
            note = "Use with bundled ARM64 Python 3.x runtime. Pylance itself is proprietary.",
        ),
        ExtensionItem(
            id = "ms-python.vscode-pylance",
            name = "Pylance (Proprietary)",
            namespace = "ms-python",
            version = "2024.11.1",
            description = "Proprietary Microsoft Python language server.",
            source = "MS Marketplace",
            compatibility = ExtensionCompat.RESTRICTED,
            downloadCount = 100_000_000,
            note = "License-restricted to official Microsoft VS Code. Use Pyright/BasedPyright on Open VSX.",
        ),
        ExtensionItem(
            id = "redhat.java",
            name = "Language Support for Java",
            namespace = "redhat",
            version = "1.35.1",
            description = "Eclipse JDT language server for Java IntelliSense and refactoring.",
            source = "Open VSX",
            compatibility = ExtensionCompat.NATIVE_UNSUPPORTED,
            downloadCount = 41_000_000,
            note = "Requires ARM64 JDK 17+ toolchain and high RAM (8 GB+ recommended).",
        ),
        ExtensionItem(
            id = "llvm-vs-code-extensions.vscode-clangd",
            name = "clangd",
            namespace = "llvm-vs-code-extensions",
            version = "0.1.32",
            description = "C/C++ completion, navigation, and diagnostics via LLVM clangd.",
            source = "Open VSX",
            compatibility = ExtensionCompat.NATIVE_UNSUPPORTED,
            downloadCount = 14_000_000,
            note = "Requires ARM64 clangd native binary.",
        ),
        ExtensionItem(
            id = "yzhang.markdown-all-in-one",
            name = "Markdown All in One",
            namespace = "yzhang",
            version = "3.6.2",
            description = "Keyboard shortcuts, table of contents, and auto-preview for Markdown.",
            source = "Open VSX",
            compatibility = ExtensionCompat.WORKS_NATIVE,
            installed = false,
            enabled = true,
            downloadCount = 8_500_000,
            note = "Pure JS web extension; compatible with Android hosts.",
        ),
        ExtensionItem(
            id = "redhat.vscode-yaml",
            name = "YAML",
            namespace = "redhat",
            version = "1.15.0",
            description = "YAML validation, schema auto-completion, and hover support.",
            source = "Open VSX",
            compatibility = ExtensionCompat.NODE_REQUIRED,
            downloadCount = 19_000_000,
            note = "Runs cleanly when Node.js extension host is available.",
        ),
    )

    suspend fun searchOpenVsx(query: String): ExtensionSearchResponse = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return@withContext ExtensionSearchResponse(
                items = curatedCatalog(),
                sourceNote = "Curated Open VSX compatibility catalog",
            )
        }
        try {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val req = Request.Builder()
                .url("https://open-vsx.org/api/-/search?query=$encoded&size=15")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext fallbackSearch(trimmed, "Offline catalog (HTTP ${response.code})")
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val arr = json.optJSONArray("extensions") ?: return@withContext fallbackSearch(trimmed, "Offline catalog")
                val parsed = (0 until arr.length()).map { idx ->
                    val obj = arr.getJSONObject(idx)
                    val ns = obj.optString("namespace", "open-vsx")
                    val name = obj.optString("name", "extension")
                    val displayName = obj.optString("displayName", name)
                    val desc = obj.optString("description", "")
                    val ver = obj.optString("version", "latest")
                    val dl = obj.optLong("downloadCount", 0L)
                    ExtensionItem(
                        id = "$ns.$name",
                        name = displayName,
                        namespace = ns,
                        version = ver,
                        description = desc,
                        source = "Open VSX (live)",
                        compatibility = classifyCompat(name, desc),
                        installed = false,
                        enabled = true,
                        downloadCount = dl,
                        note = "Fetched live from open-vsx.org registry.",
                    )
                }
                ExtensionSearchResponse(
                    items = parsed.ifEmpty { curatedCatalog() },
                    sourceNote = "Live Open VSX (${parsed.size} results)",
                )
            }
        } catch (_: Exception) {
            fallbackSearch(trimmed, "Offline catalog (network unavailable)")
        }
    }

    private fun fallbackSearch(query: String, note: String): ExtensionSearchResponse {
        val q = query.lowercase()
        val matches = curatedCatalog().filter {
            it.name.lowercase().contains(q) ||
                it.id.lowercase().contains(q) ||
                it.description.lowercase().contains(q)
        }
        return ExtensionSearchResponse(
            items = matches,
            sourceNote = note,
        )
    }

    private fun classifyCompat(name: String, desc: String): ExtensionCompat {
        val text = "$name $desc".lowercase()
        return when {
            "theme" in text || "icon" in text || "markdown" in text || "prettier" in text -> ExtensionCompat.WORKS_NATIVE
            "clangd" in text || "rust-analyzer" in text || "java" in text || "lldb" in text -> ExtensionCompat.NATIVE_UNSUPPORTED
            "pylance" in text || "copilot" in text -> ExtensionCompat.RESTRICTED
            else -> ExtensionCompat.NODE_REQUIRED
        }
    }
}
