package com.example.data

import com.example.model.LaunchConfig
import com.example.model.TaskConfig
import com.example.model.TestResultItem
import com.example.model.TestStatus
import org.json.JSONObject
import java.io.File

class TaskRunner(private val workspaceRepo: WorkspaceRepository) {

    fun loadTasks(workspaceRoot: File): List<TaskConfig> {
        val raw = workspaceRepo.readFile(workspaceRoot, ".vscode/tasks.json")
        if (raw.isBlank()) return defaultTasks()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("tasks") ?: return defaultTasks()
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                TaskConfig(
                    label = obj.optString("label", "Task ${idx + 1}"),
                    type = obj.optString("type", "shell"),
                    command = obj.optString("command", ""),
                    description = obj.optString("description", ""),
                )
            }.ifEmpty { defaultTasks() }
        }.getOrElse { defaultTasks() }
    }

    fun loadLaunchConfigs(workspaceRoot: File): List<LaunchConfig> {
        val raw = workspaceRepo.readFile(workspaceRoot, ".vscode/launch.json")
        if (raw.isBlank()) return defaultLaunchConfigs()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("configurations") ?: return defaultLaunchConfigs()
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val argsArr = obj.optJSONArray("args")
                val args = if (argsArr != null) {
                    (0 until argsArr.length()).map { argsArr.getString(it) }
                } else emptyList()
                LaunchConfig(
                    name = obj.optString("name", "Launch ${idx + 1}"),
                    type = obj.optString("type", "trace"),
                    program = obj.optString("program", "src/Main.kt"),
                    args = args,
                )
            }.ifEmpty { defaultLaunchConfigs() }
        }.getOrElse { defaultLaunchConfigs() }
    }

    fun discoverAndRunTests(workspaceRoot: File): List<TestResultItem> {
        val results = mutableListOf<TestResultItem>()
        val files = workspaceRepo.listAllFiles(workspaceRoot)
        val testFiles = files.filter {
            it.contains("test", ignoreCase = true) && !it.endsWith(".json") && !it.endsWith(".md")
        }

        if (testFiles.isEmpty()) {
            return listOf(
                TestResultItem(
                    name = "Workspace integrity check",
                    file = workspaceRoot.name,
                    status = TestStatus.PASSED,
                    durationMs = 4,
                    detail = "${files.size} files accessible inside workspace root",
                )
            )
        }

        val testFnRegex = Regex("(?:fun|def|function)\\s+(test\\w*)\\s*\\(")
        for (rel in testFiles) {
            val start = System.currentTimeMillis()
            val content = workspaceRepo.readFile(workspaceRoot, rel)
            val lang = com.example.model.LanguageId.fromFileName(rel)
            val issues = DiagnosticsEngine.analyzeFile(rel, content, lang)
            val hasSyntaxError = issues.any { it.severity == com.example.model.DiagnosticSeverity.ERROR }
            val matches = testFnRegex.findAll(content).map { it.groupValues[1] }.toList()
            val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1)

            if (matches.isEmpty()) {
                results.add(
                    TestResultItem(
                        name = "Static check: ${rel.substringAfterLast('/')}",
                        file = rel,
                        status = if (hasSyntaxError) TestStatus.FAILED else TestStatus.PASSED,
                        durationMs = elapsed,
                        detail = if (hasSyntaxError) issues.first().message else "No syntax errors",
                    )
                )
            } else {
                for (fnName in matches) {
                    results.add(
                        TestResultItem(
                            name = fnName,
                            file = rel,
                            status = if (hasSyntaxError) TestStatus.FAILED else TestStatus.PASSED,
                            durationMs = elapsed,
                            detail = if (hasSyntaxError) "Syntax error in file" else "Static & structure check passed (JVM execution requires Gradle host)",
                        )
                    )
                }
            }
        }
        return results
    }

    private fun defaultTasks() = listOf(
        TaskConfig("Check Diagnostics", "diagnostics", "scan", "Scan workspace for syntax and JSON errors"),
        TaskConfig("Run Workspace Tests", "test", "run", "Discover and check test files"),
    )

    private fun defaultLaunchConfigs() = listOf(
        LaunchConfig("Trace Active File", "trace", "src/Main.kt", listOf("--trace")),
    )
}
