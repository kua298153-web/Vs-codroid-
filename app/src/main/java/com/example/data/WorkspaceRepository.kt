package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.FileEntry
import com.example.model.SearchHit
import java.io.File

class WorkspaceRepository(private val baseRoot: File) {

    init {
        if (!baseRoot.exists()) baseRoot.mkdirs()
    }

    fun listWorkspaces(): List<String> =
        baseRoot.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()

    fun workspaceDir(name: String): File {
        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "-").ifBlank { "workspace" }
        val dir = File(baseRoot, safeName)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun resolveSafe(workspaceRoot: File, relativePath: String): File {
        val cleaned = relativePath.trimStart('/', '\\')
        val candidate = File(workspaceRoot, cleaned).canonicalFile
        val rootCanonical = workspaceRoot.canonicalFile
        require(candidate.path == rootCanonical.path || candidate.path.startsWith(rootCanonical.path + File.separator)) {
            "Path escapes workspace root: $relativePath"
        }
        return candidate
    }

    fun ensureStarterWorkspace(name: String = "starter-android-app"): File {
        val dir = workspaceDir(name)
        val marker = File(dir, "README.md")
        if (dir.listFiles().isNullOrEmpty() || !marker.exists()) {
            seedStarterFiles(dir)
        }
        return dir
    }

    fun createWorkspace(name: String, template: String = "kotlin"): File {
        val dir = workspaceDir(name)
        when (template) {
            "python" -> seedPythonFiles(dir)
            "web" -> seedWebFiles(dir)
            else -> seedStarterFiles(dir)
        }
        return dir
    }

    fun buildFileTree(workspaceRoot: File, expandedFolders: Set<String>): List<FileEntry> {
        val result = mutableListOf<FileEntry>()
        fun walk(dir: File, depth: Int) {
            val children = dir.listFiles()
                ?.filter { it.name != ".vscodroid_git" }
                ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                .orEmpty()
            for (child in children) {
                val rel = child.relativeTo(workspaceRoot).invariantSeparatorsPath
                result.add(
                    FileEntry(
                        relativePath = rel,
                        name = child.name,
                        isDirectory = child.isDirectory,
                        depth = depth,
                        sizeBytes = if (child.isFile) child.length() else 0L,
                    )
                )
                if (child.isDirectory && rel in expandedFolders) {
                    walk(child, depth + 1)
                }
            }
        }
        walk(workspaceRoot, 0)
        return result
    }

    fun listAllFiles(workspaceRoot: File): List<String> {
        val result = mutableListOf<String>()
        workspaceRoot.walkTopDown()
            .onEnter { it.name != ".vscodroid_git" && it.name != "build" && it.name != "node_modules" }
            .filter { it.isFile }
            .forEach { result.add(it.relativeTo(workspaceRoot).invariantSeparatorsPath) }
        return result.sorted()
    }

    fun readFile(workspaceRoot: File, relativePath: String): String {
        val file = resolveSafe(workspaceRoot, relativePath)
        if (!file.exists() || !file.isFile) return ""
        if (file.length() > 512_000L) {
            return "// File exceeds 500 KB mobile editor preview cap (${file.length()} bytes)."
        }
        return file.readText(Charsets.UTF_8)
    }

    fun writeFile(workspaceRoot: File, relativePath: String, content: String) {
        val file = resolveSafe(workspaceRoot, relativePath)
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        file.writeText(content, Charsets.UTF_8)
    }

    fun createFile(workspaceRoot: File, relativePath: String, initialContent: String = ""): Boolean {
        val file = resolveSafe(workspaceRoot, relativePath)
        if (file.exists()) return false
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        file.writeText(initialContent, Charsets.UTF_8)
        return true
    }

    fun createDirectory(workspaceRoot: File, relativePath: String): Boolean {
        val dir = resolveSafe(workspaceRoot, relativePath)
        if (dir.exists()) return false
        return dir.mkdirs()
    }

    fun deletePath(workspaceRoot: File, relativePath: String): Boolean {
        val target = resolveSafe(workspaceRoot, relativePath)
        if (target.canonicalPath == workspaceRoot.canonicalPath) return false
        return if (target.isDirectory) target.deleteRecursively() else target.delete()
    }

    fun renamePath(workspaceRoot: File, oldRel: String, newName: String): String? {
        val src = resolveSafe(workspaceRoot, oldRel)
        if (!src.exists()) return null
        val sanitized = newName.replace(Regex("[/\\\\]"), "")
        if (sanitized.isBlank()) return null
        val destParent = src.parentFile ?: workspaceRoot
        val dest = resolveSafe(workspaceRoot, File(destParent, sanitized).relativeTo(workspaceRoot).invariantSeparatorsPath)
        return if (src.renameTo(dest)) {
            dest.relativeTo(workspaceRoot).invariantSeparatorsPath
        } else {
            null
        }
    }

    fun searchInWorkspace(
        workspaceRoot: File,
        query: String,
        caseSensitive: Boolean,
        maxHits: Int = 200,
    ): List<SearchHit> {
        if (query.isBlank()) return emptyList()
        val hits = mutableListOf<SearchHit>()
        val needle = if (caseSensitive) query else query.lowercase()
        for (rel in listAllFiles(workspaceRoot)) {
            val content = readFile(workspaceRoot, rel)
            val lines = content.split('\n')
            for ((idx, line) in lines.withIndex()) {
                val haystack = if (caseSensitive) line else line.lowercase()
                val pos = haystack.indexOf(needle)
                if (pos >= 0) {
                    hits.add(
                        SearchHit(
                            relativePath = rel,
                            line = idx + 1,
                            preview = line.trim().take(120),
                            matchStart = pos,
                            matchEnd = pos + needle.length,
                        )
                    )
                    if (hits.size >= maxHits) return hits
                }
            }
        }
        return hits
    }

    fun importFromSafTree(context: Context, treeUri: Uri): File? {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val folderName = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "imported-project" }
        val targetRoot = workspaceDir(folderName)
        var importedCount = 0

        fun copyChildren(parentDocId: String, localDir: File, depth: Int) {
            if (depth > 4 || importedCount > 120) return
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext() && importedCount <= 120) {
                    val childId = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2) ?: ""
                    val size = cursor.getLong(3)
                    if (name.startsWith(".git") || name == "node_modules" || name == "build") continue
                    val dest = File(localDir, name)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        dest.mkdirs()
                        copyChildren(childId, dest, depth + 1)
                    } else if (size <= 512_000L) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        runCatching {
                            context.contentResolver.openInputStream(docUri)?.use { input ->
                                dest.outputStream().use { output -> input.copyTo(output) }
                            }
                            importedCount++
                        }
                    }
                }
            }
        }

        copyChildren(docId, targetRoot, 0)
        return targetRoot
    }

    private fun seedStarterFiles(root: File) {
        writeFile(
            root,
            "README.md",
            """
            # VSCodroid Starter Workspace

            Welcome to **VSCodroid** — a VS Code-class Android IDE.

            ## Try These Workflows
            - Edit `src/Main.kt` with live syntax highlighting and diagnostics.
            - Open `web/index.html` or this `README.md` and tap **Preview**.
            - Open **Source Control** to initialize, stage, diff, and commit changes.
            - Open **Terminal** and run `ls`, `cat README.md`, `grep fun src`, `git status`, or `tasks`.
            - Tap **Command Palette** for quick actions and theme switching.
            """.trimIndent()
        )
        writeFile(
            root,
            "src/Main.kt",
            """
            package app.demo

            data class Task(val id: Int, val title: String, val done: Boolean = false)

            class TaskService {
                private val items = mutableListOf(
                    Task(1, "Inspect parity matrix", done = true),
                    Task(2, "Wire SAF folder import", done = true),
                    Task(3, "Run local diagnostics", done = false),
                )

                fun listOpen(): List<Task> = items.filter { !it.done }

                fun complete(id: Int): Boolean {
                    val idx = items.indexOfFirst { it.id == id }
                    if (idx < 0) return false
                    items[idx] = items[idx].copy(done = true)
                    return true
                }
            }

            fun main() {
                val service = TaskService()
                // TODO: Export summary JSON to build report
                val open = service.listOpen()
                println("Open tasks: ${'$'}{open.size}")
            }
            """.trimIndent()
        )
        writeFile(
            root,
            "web/index.html",
            """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <title>VSCodroid Preview</title>
              <style>
                body { font-family: system-ui, sans-serif; background: #0e131b; color: #e6edf3; padding: 24px; }
                .card { background: #181d26; border: 1px solid #283141; border-radius: 12px; padding: 20px; max-width: 480px; }
                h1 { color: #38bdf8; margin-top: 0; font-size: 20px; }
                .badge { display: inline-block; padding: 4px 10px; border-radius: 99px; background: #12344d; color: #7dd3fc; font-size: 12px; }
              </style>
            </head>
            <body>
              <div class="card">
                <span class="badge">Sandboxed Local Preview</span>
                <h1>Hello from VSCodroid</h1>
                <p>Edit this HTML file and tap <strong>Preview</strong> to see live updates directly inside the IDE.</p>
              </div>
            </body>
            </html>
            """.trimIndent()
        )
        writeFile(
            root,
            "tests/TaskServiceTest.kt",
            """
            package app.demo

            class TaskServiceTest {
                fun testInitialOpenTasks() {
                    val svc = TaskService()
                    check(svc.listOpen().size == 1)
                }

                fun testCompleteTask() {
                    val svc = TaskService()
                    check(svc.complete(3))
                    check(svc.listOpen().isEmpty())
                }
            }
            """.trimIndent()
        )
        writeFile(
            root,
            ".vscode/tasks.json",
            """
            {
              "version": "2.0.0",
              "tasks": [
                {
                  "label": "Check Diagnostics",
                  "type": "diagnostics",
                  "command": "scan",
                  "description": "Scan all workspace files for syntax, JSON, and style issues"
                },
                {
                  "label": "Run Workspace Tests",
                  "type": "test",
                  "command": "run",
                  "description": "Discover and execute lightweight workspace verification checks"
                },
                {
                  "label": "Show System Info",
                  "type": "shell",
                  "command": "uname -a && pwd",
                  "description": "Execute Android shell command inside active workspace"
                }
              ]
            }
            """.trimIndent()
        )
        writeFile(
            root,
            ".vscode/launch.json",
            """
            {
              "version": "0.2.0",
              "configurations": [
                {
                  "name": "Trace Main.kt",
                  "type": "trace",
                  "program": "src/Main.kt",
                  "args": ["--verbose"]
                }
              ]
            }
            """.trimIndent()
        )
        writeFile(
            root,
            ".vscode/settings.json",
            """
            {
              "editor.fontSize": 13,
              "editor.tabSize": 4,
              "editor.wordWrap": "off",
              "files.autoSave": "afterDelay"
            }
            """.trimIndent()
        )
    }

    private fun seedPythonFiles(root: File) {
        writeFile(
            root,
            "README.md",
            "# Python API Starter\n\nMinimal FastAPI-style layout ready for editing and review."
        )
        writeFile(
            root,
            "app.py",
            """
            from dataclasses import dataclass

            @dataclass
            class HealthReport:
                status: str
                version: str

            def check_health() -> HealthReport:
                # TODO: Add database latency probe
                return HealthReport(status="ok", version="1.0.0")

            if __name__ == "__main__":
                report = check_health()
                print(f"Service status: {report.status} (v{report.version})")
            """.trimIndent()
        )
        writeFile(
            root,
            "config.json",
            """
            {
              "host": "127.0.0.1",
              "port": 8080,
              "debug": false
            }
            """.trimIndent()
        )
        writeFile(
            root,
            ".vscode/tasks.json",
            """
            {
              "version": "2.0.0",
              "tasks": [
                { "label": "Check Diagnostics", "type": "diagnostics", "command": "scan" }
              ]
            }
            """.trimIndent()
        )
    }

    private fun seedWebFiles(root: File) {
        writeFile(
            root,
            "README.md",
            "# Web Starter\n\nOpen `index.html` and tap **Preview** to inspect live layout changes."
        )
        writeFile(
            root,
            "index.html",
            """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="UTF-8" />
              <title>Web App</title>
              <link rel="stylesheet" href="styles.css" />
            </head>
            <body>
              <main>
                <h1>VSCodroid Web App</h1>
                <p>Built cleanly on Android with live preview.</p>
              </main>
            </body>
            </html>
            """.trimIndent()
        )
        writeFile(
            root,
            "styles.css",
            """
            body {
                background: #0e131b;
                color: #e6edf3;
                font-family: sans-serif;
                padding: 20px;
            }
            h1 {
                color: #38bdf8;
            }
            """.trimIndent()
        )
        writeFile(
            root,
            "main.js",
            """
            function greet(name) {
                return "Hello, " + name + "!";
            }

            console.log(greet("VSCodroid"));
            """.trimIndent()
        )
    }

    companion object {
        fun forContext(context: Context): WorkspaceRepository =
            WorkspaceRepository(File(context.filesDir, "workspaces"))
    }
}
