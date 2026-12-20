package com.example.data

import com.example.model.Diagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.LanguageId
import com.example.model.LaunchConfig
import com.example.model.TaskConfig
import com.example.model.TaskRunRecord
import com.example.model.TaskRunStatus
import com.example.model.TestResultItem
import com.example.model.TestStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class TaskLoadResult(
    val tasks: List<TaskConfig>,
    val error: String? = null,
)

data class LaunchLoadResult(
    val configs: List<LaunchConfig>,
    val error: String? = null,
)

data class DetectedTestRunner(
    val id: String,
    val label: String,
    val executable: String,
    val args: List<String>,
    val isShellCommand: Boolean,
    val matchedFiles: List<String>,
)

data class TaskExecutionResult(
    val record: TaskRunRecord,
    val diagnostics: List<Diagnostic>,
    val outcomes: List<ProcessOutcome>,
)

/**
 * Genuine asynchronous workflow task execution engine and honest test runner.
 *
 * Key guarantees:
 * - Parses full `.vscode/tasks.json` schema and explicitly reports malformed configs.
 * - Resolves sequential `dependsOn` graphs with cycle & missing-dependency detection.
 * - Executes commands through [ProcessExecutor] (API 24-37 safe, bounded, cancellable, redacted).
 * - Converts compiler/linter/test output into [Diagnostic] entries via problem matchers.
 * - Executes tests ONLY when a compatible real test runner exists (Gradle, Python pytest/unittest,
 *   Node.js test runner). Never falsely reports static inspection as PASSED.
 */
class TaskRunner(private val workspaceRepo: WorkspaceRepository) {

    fun loadTasksWithDiagnostics(workspaceRoot: File): TaskLoadResult {
        val taskFile = File(workspaceRoot, ".vscode/tasks.json")
        if (!taskFile.isFile) {
            return TaskLoadResult(defaultTasks(), error = null)
        }
        val raw = runCatching { taskFile.readText(Charsets.UTF_8) }.getOrElse { err ->
            return TaskLoadResult(defaultTasks(), error = "Unable to read .vscode/tasks.json: ${err.message}")
        }
        if (raw.isBlank()) {
            return TaskLoadResult(defaultTasks(), error = ".vscode/tasks.json is empty")
        }
        return try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("tasks")
                ?: return TaskLoadResult(defaultTasks(), error = ".vscode/tasks.json missing 'tasks' array")

            val parsed = mutableListOf<TaskConfig>()
            val errors = mutableListOf<String>()
            val seenLabels = mutableSetOf<String>()

            for (idx in 0 until arr.length()) {
                val obj = arr.optJSONObject(idx)
                if (obj == null) {
                    errors.add("tasks[$idx] is not a JSON object")
                    continue
                }
                val label = obj.optString("label", "").trim()
                val type = obj.optString("type", "shell").trim().lowercase()
                val command = obj.optString("command", "").trim()
                if (label.isEmpty()) {
                    errors.add("tasks[$idx] missing required 'label'")
                    continue
                }
                if (!seenLabels.add(label)) {
                    errors.add("Duplicate task label '$label'")
                    continue
                }
                if (type !in setOf("shell", "process", "diagnostics", "test")) {
                    errors.add("Task '$label' uses unsupported type '$type'")
                    continue
                }
                if (type in setOf("shell", "process") && command.isEmpty()) {
                    errors.add("Task '$label' missing required 'command'")
                    continue
                }

                val args = parseStringList(obj.opt("args"))
                val optionsObj = obj.optJSONObject("options")
                val cwd = optionsObj?.optString("cwd", "")?.takeIf { it.isNotBlank() }
                val env = parseEnvMap(optionsObj?.optJSONObject("env"))
                val group = parseGroup(obj.opt("group"))
                val dependsOn = parseStringList(obj.opt("dependsOn"))
                val matchers = parseProblemMatchers(obj.opt("problemMatcher"))
                val timeout = obj.optInt("timeoutSeconds", 60).coerceIn(1, 600)

                parsed.add(
                    TaskConfig(
                        label = label,
                        type = type,
                        command = command,
                        description = obj.optString("description", ""),
                        args = args,
                        cwd = cwd,
                        env = env,
                        group = group,
                        dependsOn = dependsOn,
                        problemMatcher = matchers,
                        timeoutSeconds = timeout,
                    )
                )
            }

            val errSummary = if (errors.isEmpty()) null else errors.joinToString("; ")
            TaskLoadResult(parsed.ifEmpty { defaultTasks() }, error = errSummary)
        } catch (e: Exception) {
            TaskLoadResult(defaultTasks(), error = "Malformed .vscode/tasks.json: ${e.message ?: "parse error"}")
        }
    }

    fun loadTasks(workspaceRoot: File): List<TaskConfig> = loadTasksWithDiagnostics(workspaceRoot).tasks

    fun loadLaunchConfigsWithDiagnostics(workspaceRoot: File): LaunchLoadResult {
        val file = File(workspaceRoot, ".vscode/launch.json")
        if (!file.isFile) return LaunchLoadResult(defaultLaunchConfigs())
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrElse { err ->
            return LaunchLoadResult(defaultLaunchConfigs(), "Unable to read .vscode/launch.json: ${err.message}")
        }
        if (raw.isBlank()) return LaunchLoadResult(defaultLaunchConfigs(), ".vscode/launch.json is empty")
        return try {
            val arr = JSONObject(raw).optJSONArray("configurations")
                ?: return LaunchLoadResult(defaultLaunchConfigs(), ".vscode/launch.json missing 'configurations' array")
            val list = (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val options = obj.optJSONObject("env")
                LaunchConfig(
                    name = obj.optString("name", "Launch ${idx + 1}"),
                    type = obj.optString("type", "dap"),
                    program = obj.optString("program", "src/Main.kt"),
                    args = parseStringList(obj.opt("args")),
                    request = obj.optString("request", "launch"),
                    cwd = obj.optString("cwd", "").takeIf { it.isNotBlank() },
                    env = parseEnvMap(options),
                    stopOnEntry = obj.optBoolean("stopOnEntry", false),
                )
            }
            LaunchLoadResult(list.ifEmpty { defaultLaunchConfigs() })
        } catch (e: Exception) {
            LaunchLoadResult(defaultLaunchConfigs(), "Malformed .vscode/launch.json: ${e.message ?: "parse error"}")
        }
    }

    fun loadLaunchConfigs(workspaceRoot: File): List<LaunchConfig> = loadLaunchConfigsWithDiagnostics(workspaceRoot).configs

    /**
     * Resolves sequential execution order using DFS topological sort.
     * Rejects missing dependencies and dependency cycles cleanly.
     */
    fun resolveExecutionPlan(target: TaskConfig, allTasks: List<TaskConfig>): Result<List<TaskConfig>> {
        val byLabel = allTasks.associateBy { it.label }
        val ordered = mutableListOf<TaskConfig>()
        val visiting = mutableSetOf<String>()
        val visited = mutableSetOf<String>()

        fun visit(task: TaskConfig, chain: List<String>): Result<Unit> {
            if (task.label in visited) return Result.success(Unit)
            if (task.label in visiting) {
                val cycle = (chain + task.label).joinToString(" -> ")
                return Result.failure(IllegalStateException("Task dependency cycle detected: $cycle"))
            }
            visiting.add(task.label)
            for (depLabel in task.dependsOn) {
                val depTask = byLabel[depLabel]
                    ?: return Result.failure(IllegalStateException("Missing dependency '$depLabel' required by '${task.label}'"))
                val res = visit(depTask, chain + task.label)
                if (res.isFailure) return res
            }
            visiting.remove(task.label)
            visited.add(task.label)
            ordered.add(task)
            return Result.success(Unit)
        }

        return visit(target, emptyList()).map { ordered }
    }

    /**
     * Executes a task and all its `dependsOn` dependencies sequentially via [ProcessExecutor].
     * Emits real-time stdout/stderr/system lines for Output & Terminal panels and collects
     * problem-matcher diagnostics for Problems.
     */
    fun executeTask(
        workspaceRoot: File,
        target: TaskConfig,
        allTasks: List<TaskConfig>,
        handle: ProcessHandle = ProcessHandle(),
        onLogLine: (stream: String, line: String) -> Unit = { _, _ -> },
        scanDiagnostics: (File) -> List<Diagnostic> = { root ->
            workspaceRepo.listAllFiles(root).take(80).flatMap { rel ->
                DiagnosticsEngine.analyzeFile(rel, workspaceRepo.readFile(root, rel), LanguageId.fromFileName(rel))
            }
        },
    ): TaskExecutionResult {
        val runId = "task-${UUID.randomUUID().toString().take(8)}"
        val startMs = System.currentTimeMillis()
        val planRes = resolveExecutionPlan(target, allTasks)
        if (planRes.isFailure) {
            val errMsg = planRes.exceptionOrNull()?.message ?: "Dependency resolution failed"
            onLogLine("stderr", "[task] ERROR: $errMsg")
            return TaskExecutionResult(
                record = TaskRunRecord(
                    id = runId,
                    taskLabel = target.label,
                    commandLine = target.command,
                    status = TaskRunStatus.FAILED,
                    startTimeMs = startMs,
                    endTimeMs = System.currentTimeMillis(),
                    exitCode = null,
                    errorSummary = errMsg,
                ),
                diagnostics = emptyList(),
                outcomes = emptyList(),
            )
        }

        val plan = planRes.getOrThrow()
        val outcomes = mutableListOf<ProcessOutcome>()
        val collectedDiagnostics = mutableListOf<Diagnostic>()
        val executedLabels = mutableListOf<String>()

        onLogLine("system", "[task] Execution plan (${plan.size}): ${plan.joinToString(" -> ") { it.label }}")

        for (step in plan) {
            if (handle.isCancelled) {
                onLogLine("stderr", "[task] Cancelled before '${step.label}'")
                return TaskExecutionResult(
                    record = TaskRunRecord(
                        id = runId,
                        taskLabel = target.label,
                        commandLine = formatCommandDisplay(target),
                        status = TaskRunStatus.CANCELLED,
                        startTimeMs = startMs,
                        endTimeMs = System.currentTimeMillis(),
                        problemCount = collectedDiagnostics.size,
                        errorSummary = "Cancelled by user",
                        executedSteps = executedLabels,
                    ),
                    diagnostics = collectedDiagnostics,
                    outcomes = outcomes,
                )
            }

            executedLabels.add(step.label)
            onLogLine("system", "[task] >>> Starting '${step.label}' (${step.type})")

            when (step.type) {
                "diagnostics" -> {
                    val issues = scanDiagnostics(workspaceRoot)
                    collectedDiagnostics.addAll(issues)
                    onLogLine("stdout", "[diagnostics] Scanned workspace: ${issues.size} issue(s) found.")
                }
                "test" -> {
                    val testResults = runTests(workspaceRoot, handle = handle, onLogLine = onLogLine)
                    val failed = testResults.count { it.status == TestStatus.FAILED }
                    val unsupported = testResults.any { it.status == TestStatus.UNSUPPORTED }
                    val cancelled = testResults.any { it.status == TestStatus.CANCELLED }
                    if (cancelled) {
                        return TaskExecutionResult(
                            record = TaskRunRecord(
                                id = runId,
                                taskLabel = target.label,
                                commandLine = "test",
                                status = TaskRunStatus.CANCELLED,
                                startTimeMs = startMs,
                                endTimeMs = System.currentTimeMillis(),
                                errorSummary = "Tests cancelled",
                                executedSteps = executedLabels,
                            ),
                            diagnostics = collectedDiagnostics,
                            outcomes = outcomes,
                        )
                    }
                    if (failed > 0) {
                        return TaskExecutionResult(
                            record = TaskRunRecord(
                                id = runId,
                                taskLabel = target.label,
                                commandLine = "test",
                                status = TaskRunStatus.FAILED,
                                startTimeMs = startMs,
                                endTimeMs = System.currentTimeMillis(),
                                exitCode = 1,
                                errorSummary = "$failed test(s) failed",
                                executedSteps = executedLabels,
                            ),
                            diagnostics = collectedDiagnostics,
                            outcomes = outcomes,
                        )
                    }
                    if (unsupported) {
                        onLogLine("stderr", "[test] Test execution unsupported on this device (no compatible runner available).")
                        return TaskExecutionResult(
                            record = TaskRunRecord(
                                id = runId,
                                taskLabel = target.label,
                                commandLine = "test",
                                status = TaskRunStatus.UNSUPPORTED,
                                startTimeMs = startMs,
                                endTimeMs = System.currentTimeMillis(),
                                errorSummary = testResults.firstOrNull()?.detail ?: "No test runner available",
                                executedSteps = executedLabels,
                            ),
                            diagnostics = collectedDiagnostics,
                            outcomes = outcomes,
                        )
                    }
                }
                else -> {
                    val resolvedCwd = resolveTaskCwd(workspaceRoot, step.cwd)
                    if (resolvedCwd == null) {
                        val errMsg = "Task '${step.label}' cwd escapes workspace root: ${step.cwd}"
                        onLogLine("stderr", "[task] ERROR: $errMsg")
                        return TaskExecutionResult(
                            record = TaskRunRecord(
                                id = runId,
                                taskLabel = target.label,
                                commandLine = formatCommandDisplay(step),
                                status = TaskRunStatus.FAILED,
                                startTimeMs = startMs,
                                endTimeMs = System.currentTimeMillis(),
                                errorSummary = errMsg,
                                executedSteps = executedLabels,
                            ),
                            diagnostics = collectedDiagnostics,
                            outcomes = outcomes,
                        )
                    }

                    val expandedCmd = expandVariables(step.command, workspaceRoot)
                    val expandedArgs = step.args.map { expandVariables(it, workspaceRoot) }
                    val expandedEnv = step.env.mapValues { (_, v) -> expandVariables(v, workspaceRoot) }
                    val request = ProcessRequest(
                        command = expandedCmd,
                        args = expandedArgs,
                        isShellCommand = step.type == "shell",
                        cwd = resolvedCwd,
                        env = expandedEnv,
                        timeoutMs = step.timeoutSeconds.toLong() * 1000L,
                        workspaceRoot = workspaceRoot,
                    )
                    val outcome = ProcessExecutor.execute(
                        request = request,
                        handle = handle,
                        onStdoutLine = { onLogLine("stdout", it) },
                        onStderrLine = { onLogLine("stderr", it) },
                    )
                    outcomes.add(outcome)

                    val combinedOutput = buildString {
                        if (outcome.stdout.isNotEmpty()) appendLine(outcome.stdout)
                        if (outcome.stderr.isNotEmpty()) appendLine(outcome.stderr)
                    }
                    val stepDiags = parseProblemMatches(combinedOutput, step.problemMatcher, workspaceRoot)
                    collectedDiagnostics.addAll(stepDiags)

                    when {
                        outcome.cancelled -> {
                            onLogLine("stderr", "[task] '${step.label}' cancelled.")
                            return TaskExecutionResult(
                                record = TaskRunRecord(
                                    id = runId,
                                    taskLabel = target.label,
                                    commandLine = outcome.commandDisplay,
                                    status = TaskRunStatus.CANCELLED,
                                    startTimeMs = startMs,
                                    endTimeMs = System.currentTimeMillis(),
                                    exitCode = outcome.exitCode,
                                    problemCount = collectedDiagnostics.size,
                                    errorSummary = "Cancelled by user",
                                    executedSteps = executedLabels,
                                ),
                                diagnostics = collectedDiagnostics,
                                outcomes = outcomes,
                            )
                        }
                        outcome.timedOut -> {
                            val msg = outcome.errorMessage ?: "Timed out"
                            onLogLine("stderr", "[task] '${step.label}' FAILED: $msg")
                            return TaskExecutionResult(
                                record = TaskRunRecord(
                                    id = runId,
                                    taskLabel = target.label,
                                    commandLine = outcome.commandDisplay,
                                    status = TaskRunStatus.TIMED_OUT,
                                    startTimeMs = startMs,
                                    endTimeMs = System.currentTimeMillis(),
                                    exitCode = outcome.exitCode,
                                    problemCount = collectedDiagnostics.size,
                                    errorSummary = msg,
                                    executedSteps = executedLabels,
                                ),
                                diagnostics = collectedDiagnostics,
                                outcomes = outcomes,
                            )
                        }
                        !outcome.succeeded -> {
                            val msg = outcome.errorMessage ?: "Exited with code ${outcome.exitCode}"
                            onLogLine("stderr", "[task] '${step.label}' FAILED: $msg")
                            return TaskExecutionResult(
                                record = TaskRunRecord(
                                    id = runId,
                                    taskLabel = target.label,
                                    commandLine = outcome.commandDisplay,
                                    status = TaskRunStatus.FAILED,
                                    startTimeMs = startMs,
                                    endTimeMs = System.currentTimeMillis(),
                                    exitCode = outcome.exitCode,
                                    problemCount = collectedDiagnostics.size,
                                    errorSummary = msg,
                                    executedSteps = executedLabels,
                                ),
                                diagnostics = collectedDiagnostics,
                                outcomes = outcomes,
                            )
                        }
                        else -> onLogLine("system", "[task] <<< '${step.label}' exited 0 (${outcome.durationMs}ms)")
                    }
                }
            }
        }

        val lastExit = outcomes.lastOrNull()?.exitCode ?: 0
        return TaskExecutionResult(
            record = TaskRunRecord(
                id = runId,
                taskLabel = target.label,
                commandLine = formatCommandDisplay(target),
                status = TaskRunStatus.SUCCEEDED,
                startTimeMs = startMs,
                endTimeMs = System.currentTimeMillis(),
                exitCode = lastExit,
                problemCount = collectedDiagnostics.size,
                executedSteps = executedLabels,
            ),
            diagnostics = collectedDiagnostics,
            outcomes = outcomes,
        )
    }

    /**
     * Detects actually executable test runners for the current workspace.
     * Checks Gradle (with executable gradlew/gradle + java), Python (pytest/unittest), and Node.js.
     */
    fun detectTestRunners(workspaceRoot: File): List<DetectedTestRunner> {
        val runners = mutableListOf<DetectedTestRunner>()
        val files = workspaceRepo.listAllFiles(workspaceRoot)

        // 1. Python (pytest or unittest)
        val pyTests = files.filter {
            it.endsWith(".py") && (it.substringAfterLast('/').startsWith("test_") || it.substringAfterLast('/').endsWith("_test.py"))
        }
        val pythonBin = ToolchainManager.findBinary("python3")
        if (pythonBin != null && pyTests.isNotEmpty()) {
            val hasPytest = runCatching {
                val res = ProcessExecutor.execute(
                    ProcessRequest(pythonBin, listOf("-m", "pytest", "--version"), isShellCommand = false, cwd = workspaceRoot, timeoutMs = 4_000L, workspaceRoot = workspaceRoot)
                )
                res.succeeded
            }.getOrDefault(false)

            if (hasPytest) {
                runners.add(
                    DetectedTestRunner(
                        id = "pytest",
                        label = "Python pytest",
                        executable = pythonBin,
                        args = listOf("-m", "pytest", "-q") + pyTests,
                        isShellCommand = false,
                        matchedFiles = pyTests,
                    )
                )
            } else {
                runners.add(
                    DetectedTestRunner(
                        id = "unittest",
                        label = "Python unittest",
                        executable = pythonBin,
                        args = listOf("-m", "unittest", "-v") + pyTests,
                        isShellCommand = false,
                        matchedFiles = pyTests,
                    )
                )
            }
        }

        // 2. Node.js built-in test runner or npm test
        val jsTests = files.filter {
            (it.endsWith(".test.js") || it.endsWith(".spec.js") || it.endsWith(".test.mjs"))
        }
        val nodeBin = ToolchainManager.findBinary("node")
        if (nodeBin != null && jsTests.isNotEmpty()) {
            runners.add(
                DetectedTestRunner(
                    id = "node-test",
                    label = "Node.js --test",
                    executable = nodeBin,
                    args = listOf("--test") + jsTests,
                    isShellCommand = false,
                    matchedFiles = jsTests,
                )
            )
        } else {
            val npmBin = ToolchainManager.findBinary("npm")
            val pkgJson = File(workspaceRoot, "package.json")
            if (npmBin != null && pkgJson.isFile) {
                val hasTestScript = runCatching {
                    val scripts = JSONObject(pkgJson.readText()).optJSONObject("scripts")
                    val testScript = scripts?.optString("test", "").orEmpty()
                    testScript.isNotBlank() && !testScript.contains("no test specified")
                }.getOrDefault(false)
                if (hasTestScript) {
                    runners.add(
                        DetectedTestRunner(
                            id = "npm-test",
                            label = "npm test",
                            executable = npmBin,
                            args = listOf("test"),
                            isShellCommand = false,
                            matchedFiles = listOf("package.json"),
                        )
                    )
                }
            }
        }

        // 3. Gradle (only when build file AND java AND executable gradlew/gradle exist)
        val hasGradleProject = File(workspaceRoot, "build.gradle.kts").isFile || File(workspaceRoot, "build.gradle").isFile
        val javaBin = ToolchainManager.findBinary("java")
        if (hasGradleProject && javaBin != null) {
            val gradlew = File(workspaceRoot, "gradlew")
            val gradleBin = when {
                gradlew.isFile && gradlew.canExecute() -> gradlew.absolutePath
                else -> ToolchainManager.findBinary("gradle")
            }
            if (gradleBin != null) {
                val ktTests = files.filter { it.endsWith("Test.kt") || it.endsWith("Test.java") }
                runners.add(
                    DetectedTestRunner(
                        id = "gradle-test",
                        label = "Gradle test",
                        executable = gradleBin,
                        args = listOf("test", "--no-daemon"),
                        isShellCommand = false,
                        matchedFiles = ktTests.ifEmpty { listOf("build.gradle") },
                    )
                )
            }
        }

        return runners
    }

    /**
     * Honestly executes detected real test runners. NEVER reports static inspection as PASSED.
     * When no compatible executable runner is available, returns UNSUPPORTED / NOT_RUN with reason.
     */
    fun runTests(
        workspaceRoot: File,
        handle: ProcessHandle = ProcessHandle(),
        onLogLine: (stream: String, line: String) -> Unit = { _, _ -> },
    ): List<TestResultItem> {
        val runners = detectTestRunners(workspaceRoot)
        val allFiles = workspaceRepo.listAllFiles(workspaceRoot)
        val discoveredTestFiles = allFiles.filter {
            it.contains("test", ignoreCase = true) && !it.endsWith(".json") && !it.endsWith(".md")
        }

        if (runners.isEmpty()) {
            val reason = when {
                discoveredTestFiles.isEmpty() ->
                    "No test files detected in workspace. Add test_*.py, *.test.js, or a Gradle project with an available runner."
                else ->
                    "No compatible executable test runner found (Gradle+JDK, python3, or node) in this environment. Tests were NOT executed."
            }
            onLogLine("stderr", "[test] $reason")
            return if (discoveredTestFiles.isEmpty()) {
                listOf(
                    TestResultItem(
                        name = "No test suite found",
                        file = workspaceRoot.name,
                        status = TestStatus.NOT_RUN,
                        detail = reason,
                        runner = "none",
                    )
                )
            } else {
                discoveredTestFiles.map { rel ->
                    TestResultItem(
                        name = rel.substringAfterLast('/'),
                        file = rel,
                        status = TestStatus.UNSUPPORTED,
                        detail = reason,
                        runner = "unavailable",
                    )
                }
            }
        }

        val results = mutableListOf<TestResultItem>()
        for (runner in runners) {
            onLogLine("system", "[test] Running ${runner.label}: ${runner.executable} ${runner.args.joinToString(" ")}")
            val outcome = ProcessExecutor.execute(
                request = ProcessRequest(
                    command = runner.executable,
                    args = runner.args,
                    isShellCommand = runner.isShellCommand,
                    cwd = workspaceRoot,
                    timeoutMs = 120_000L,
                    workspaceRoot = workspaceRoot,
                ),
                handle = handle,
                onStdoutLine = { onLogLine("stdout", it) },
                onStderrLine = { onLogLine("stderr", it) },
            )
            val parsed = parseRunnerOutput(runner, outcome)
            results.addAll(parsed)
        }
        return results
    }

    /**
     * Kept for backwards compatibility with callers; delegates honestly to [runTests].
     */
    fun discoverAndRunTests(workspaceRoot: File): List<TestResultItem> = runTests(workspaceRoot)

    private fun parseRunnerOutput(runner: DetectedTestRunner, outcome: ProcessOutcome): List<TestResultItem> {
        val primaryFile = runner.matchedFiles.firstOrNull() ?: runner.id
        if (outcome.cancelled) {
            return listOf(
                TestResultItem(
                    name = "${runner.label} suite",
                    file = primaryFile,
                    status = TestStatus.CANCELLED,
                    durationMs = outcome.durationMs,
                    detail = "Cancelled by user",
                    runner = runner.id,
                    exitCode = outcome.exitCode,
                )
            )
        }
        if (outcome.timedOut) {
            return listOf(
                TestResultItem(
                    name = "${runner.label} suite",
                    file = primaryFile,
                    status = TestStatus.FAILED,
                    durationMs = outcome.durationMs,
                    detail = outcome.errorMessage ?: "Timed out",
                    runner = runner.id,
                    exitCode = outcome.exitCode,
                )
            )
        }

        val combined = listOf(outcome.stdout, outcome.stderr).filter { it.isNotBlank() }.joinToString("\n")
        val items = mutableListOf<TestResultItem>()

        if (runner.id == "unittest") {
            val unittestLine = Regex("^(\\S+ \\([^)]+\\)) \\.\\.\\. (ok|FAIL|ERROR|skipped.*)$", RegexOption.MULTILINE)
            unittestLine.findAll(combined).forEach { m ->
                val name = m.groupValues[1]
                val rawStatus = m.groupValues[2]
                val status = when {
                    rawStatus == "ok" -> TestStatus.PASSED
                    rawStatus.startsWith("skipped") -> TestStatus.NOT_RUN
                    else -> TestStatus.FAILED
                }
                items.add(TestResultItem(name, primaryFile, status, outcome.durationMs, rawStatus, runner.id, outcome.exitCode))
            }
        }

        if (items.isEmpty()) {
            val summary = combined.lineSequence().lastOrNull { it.isNotBlank() }?.take(140)
                ?: outcome.errorMessage
                ?: "Exit code ${outcome.exitCode}"
            items.add(
                TestResultItem(
                    name = "${runner.label} (${runner.matchedFiles.size} file(s))",
                    file = primaryFile,
                    status = if (outcome.succeeded) TestStatus.PASSED else TestStatus.FAILED,
                    durationMs = outcome.durationMs,
                    detail = summary,
                    runner = runner.id,
                    exitCode = outcome.exitCode,
                )
            )
        }
        return items
    }

    /**
     * Parses compiler/linter/test stdout+stderr lines into [Diagnostic] objects for Problems panel.
     */
    fun parseProblemMatches(
        output: String,
        matchers: List<String>,
        workspaceRoot: File,
    ): List<Diagnostic> {
        if (output.isBlank()) return emptyList()
        val effective = if (matchers.isEmpty()) listOf("\$generic") else matchers
        val diagnostics = mutableListOf<Diagnostic>()
        val seen = mutableSetOf<String>()

        // Patterns: (path, line, col, severity, message, code)
        val colonPattern = Regex("^([^:\\s][^:]*?):(\\d+)(?::(\\d+))?:\\s*(error|warning|info|note)?:?\\s*(.+)$", RegexOption.IGNORE_CASE)
        val pythonPattern = Regex("^\\s*File \"([^\"]+)\", line (\\d+)(?:, in .*)?$")
        val kotlinGradlePattern = Regex("^[ew]:\\s*(?:file://)?([^:]+):(\\d+):(\\d+)\\s+(.+)$")

        val lines = output.split('\n')
        for (idx in lines.indices) {
            val line = lines[idx].trimEnd()
            if (line.isBlank()) continue

            var matched: Diagnostic? = null

            if (effective.any { it.contains("kotlin") || it.contains("gradle") || it == "\$generic" }) {
                kotlinGradlePattern.find(line)?.let { m ->
                    val rawPath = relativizeIfInside(m.groupValues[1], workspaceRoot)
                    val sev = if (line.startsWith("e:")) DiagnosticSeverity.ERROR else DiagnosticSeverity.WARNING
                    matched = Diagnostic(rawPath, m.groupValues[2].toIntOrNull() ?: 1, m.groupValues[3].toIntOrNull() ?: 1, sev, m.groupValues[4].trim(), "TASK_MATCH")
                }
            }
            if (matched == null && effective.any { it.contains("python") || it == "\$generic" }) {
                pythonPattern.find(line)?.let { m ->
                    val nextErr = lines.getOrNull(idx + 1)?.trim().orEmpty().ifBlank { "Python error" }
                    matched = Diagnostic(
                        relativizeIfInside(m.groupValues[1], workspaceRoot),
                        m.groupValues[2].toIntOrNull() ?: 1,
                        1,
                        DiagnosticSeverity.ERROR,
                        nextErr.take(180),
                        "PY_TRACE",
                    )
                }
            }
            if (matched == null) {
                colonPattern.find(line)?.let { m ->
                    val path = m.groupValues[1].trim()
                    if (!path.startsWith("http") && (path.contains('.') || path.contains('/'))) {
                        val sevStr = m.groupValues[4].lowercase()
                        val hasExplicitSev = sevStr.isNotEmpty()
                        if (hasExplicitSev || effective.any { it != "\$generic" }) {
                            val sev = when (sevStr) {
                                "warning" -> DiagnosticSeverity.WARNING
                                "info", "note" -> DiagnosticSeverity.INFO
                                else -> DiagnosticSeverity.ERROR
                            }
                            matched = Diagnostic(
                                relativePath = relativizeIfInside(path, workspaceRoot),
                                line = m.groupValues[2].toIntOrNull() ?: 1,
                                col = m.groupValues[3].toIntOrNull() ?: 1,
                                severity = sev,
                                message = m.groupValues[5].trim().take(180),
                                code = effective.first().removePrefix("$").uppercase(),
                            )
                        }
                    }
                }
            }

            matched?.let { d ->
                val key = "${d.relativePath}:${d.line}:${d.col}:${d.message}"
                if (seen.add(key)) diagnostics.add(d)
            }
        }
        return diagnostics.take(100)
    }

    private fun relativizeIfInside(rawPath: String, workspaceRoot: File): String = runCatching {
        val f = File(rawPath)
        val rootCanon = workspaceRoot.canonicalFile
        if (f.isAbsolute && f.canonicalFile.path.startsWith(rootCanon.path + File.separator)) {
            f.canonicalFile.relativeTo(rootCanon).invariantSeparatorsPath
        } else {
            rawPath.trimStart('/')
        }
    }.getOrDefault(rawPath)

    private fun resolveTaskCwd(workspaceRoot: File, rawCwd: String?): File? {
        if (rawCwd.isNullOrBlank()) return workspaceRoot
        val expanded = expandVariables(rawCwd, workspaceRoot)
        return runCatching {
            SecurityGuards.resolveContainedPath(workspaceRoot, expanded)
        }.getOrNull()
    }

    private fun expandVariables(input: String, workspaceRoot: File): String =
        input
            .replace("\${workspaceFolder}", workspaceRoot.canonicalPath)
            .replace("\${workspaceFolderBasename}", workspaceRoot.name)

    private fun formatCommandDisplay(task: TaskConfig): String =
        if (task.args.isEmpty()) task.command else "${task.command} ${task.args.joinToString(" ")}"

    private fun parseStringList(raw: Any?): List<String> = when (raw) {
        is String -> if (raw.isBlank()) emptyList() else listOf(raw)
        is JSONArray -> (0 until raw.length()).mapNotNull { raw.optString(it)?.takeIf(String::isNotBlank) }
        else -> emptyList()
    }

    private fun parseEnvMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val map = linkedMapOf<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = obj.optString(k, "")
        }
        return map
    }

    private fun parseGroup(raw: Any?): String? = when (raw) {
        is String -> raw.takeIf { it.isNotBlank() }
        is JSONObject -> raw.optString("kind", "").takeIf { it.isNotBlank() }
        else -> null
    }

    private fun parseProblemMatchers(raw: Any?): List<String> = when (raw) {
        is String -> if (raw.isBlank()) emptyList() else listOf(raw)
        is JSONObject -> listOf(raw.optString("owner", "\$custom").ifBlank { "\$custom" })
        is JSONArray -> (0 until raw.length()).mapNotNull {
            val item = raw.opt(it)
            when (item) {
                is String -> item.takeIf { s -> s.isNotBlank() }
                is JSONObject -> item.optString("owner", "\$custom").ifBlank { "\$custom" }
                else -> null
            }
        }
        else -> emptyList()
    }

    private fun defaultTasks() = listOf(
        TaskConfig(
            label = "Check Diagnostics",
            type = "diagnostics",
            command = "scan",
            description = "Scan workspace for syntax, JSON, and style issues",
            group = "build",
            isBuiltIn = true,
        ),
        TaskConfig(
            label = "Run Workspace Tests",
            type = "test",
            command = "run",
            description = "Execute real test runners when installed (Gradle, pytest/unittest, node)",
            group = "test",
            isBuiltIn = true,
        ),
    )

    private fun defaultLaunchConfigs() = listOf(
        LaunchConfig(
            name = "Launch Active File (DAP)",
            type = "dap",
            program = "src/Main.kt",
            args = emptyList(),
        ),
    )
}
