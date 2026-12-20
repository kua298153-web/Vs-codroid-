package com.example.model

enum class ActivityTab(val label: String) {
    EXPLORER("Explorer"),
    SEARCH("Search"),
    SOURCE_CONTROL("Source Control"),
    RUN_DEBUG("Run & Debug"),
    EXTENSIONS("Extensions"),
    OUTLINE("Outline"),
    NOTEBOOKS("Notebooks & Colab"),
    AI_CHAT("AI Assistant"),
}

enum class BottomTab(val label: String) {
    TERMINAL("Terminal"),
    PROBLEMS("Problems"),
    OUTPUT("Output"),
    DEBUG_CONSOLE("Debug Console"),
    TESTS("Tests"),
}

enum class LanguageId(val label: String, val extensions: Set<String>) {
    KOTLIN("Kotlin", setOf("kt", "kts")),
    JAVA("Java", setOf("java")),
    PYTHON("Python", setOf("py")),
    JAVASCRIPT("JavaScript", setOf("js", "mjs", "cjs", "jsx")),
    TYPESCRIPT("TypeScript", setOf("ts", "mts", "tsx")),
    HTML("HTML", setOf("html", "htm")),
    CSS("CSS", setOf("css", "scss")),
    JSON("JSON", setOf("json")),
    YAML("YAML", setOf("yml", "yaml")),
    XML("XML", setOf("xml", "svg")),
    MARKDOWN("Markdown", setOf("md", "markdown")),
    SQL("SQL", setOf("sql")),
    SHELL("Shell", setOf("sh", "bash", "zsh")),
    C_CPP("C/C++", setOf("c", "h", "cpp", "hpp", "cc")),
    GO("Go", setOf("go")),
    RUST("Rust", setOf("rs")),
    PHP("PHP", setOf("php")),
    DART("Dart", setOf("dart")),
    IPYNB("Jupyter Notebook", setOf("ipynb")),
    CSV("CSV Dataset", setOf("csv")),
    TSV("TSV Dataset", setOf("tsv")),
    JSONL("JSONL Dataset", setOf("jsonl")),
    PLAIN("Plain Text", emptySet());

    companion object {
        fun fromFileName(name: String): LanguageId {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.extensions } ?: PLAIN
        }
    }
}

data class FileEntry(
    val relativePath: String,
    val name: String,
    val isDirectory: Boolean,
    val depth: Int,
    val sizeBytes: Long = 0L,
)

data class OpenTab(
    val relativePath: String,
    val name: String,
    val content: String,
    val savedContent: String,
    val language: LanguageId,
    val cursorLine: Int = 1,
    val cursorCol: Int = 1,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList(),
    val breakpoints: Set<Int> = emptySet(),
    val showDiff: Boolean = false,
    val showPreview: Boolean = false,
    val isPinned: Boolean = false,
) {
    val isDirty: Boolean get() = content != savedContent
}

enum class DiagnosticSeverity { ERROR, WARNING, INFO }

data class Diagnostic(
    val relativePath: String,
    val line: Int,
    val col: Int,
    val severity: DiagnosticSeverity,
    val message: String,
    val code: String,
    val quickFixLabel: String? = null,
)

enum class SymbolKind(val shortLabel: String) {
    CLASS("C"),
    INTERFACE("I"),
    FUNCTION("F"),
    PROPERTY("P"),
    SECTION("H"),
    KEY("K"),
}

data class CodeSymbol(
    val name: String,
    val kind: SymbolKind,
    val line: Int,
)

data class SearchHit(
    val relativePath: String,
    val line: Int,
    val preview: String,
    val matchStart: Int,
    val matchEnd: Int,
)

enum class DiffLineKind { CONTEXT, ADDED, REMOVED }

data class DiffLine(
    val kind: DiffLineKind,
    val oldLineNo: Int?,
    val newLineNo: Int?,
    val text: String,
)

enum class GitChangeStatus(val badge: String) {
    MODIFIED("M"),
    ADDED("A"),
    DELETED("D"),
    UNTRACKED("U"),
}

data class GitFileChange(
    val relativePath: String,
    val status: GitChangeStatus,
    val staged: Boolean,
)

data class GitCommit(
    val hash: String,
    val message: String,
    val author: String,
    val timestampMs: Long,
    val branch: String,
    val fileCount: Int,
)

data class GitStashEntry(
    val id: String,
    val message: String,
    val timestampMs: Long,
)

data class GitState(
    val initialized: Boolean = false,
    val currentBranch: String = "main",
    val branches: List<String> = listOf("main"),
    val changes: List<GitFileChange> = emptyList(),
    val commits: List<GitCommit> = emptyList(),
    val stashes: List<GitStashEntry> = emptyList(),
)

enum class TerminalLineKind { INPUT, OUTPUT, ERROR, SYSTEM }

data class TerminalLine(
    val text: String,
    val kind: TerminalLineKind,
)

data class TerminalSession(
    val id: String,
    val title: String,
    val cwdRelative: String = "",
    val lines: List<TerminalLine> = emptyList(),
    val history: List<String> = emptyList(),
    val envVars: Map<String, String> = mapOf(
        "TERM" to "xterm-256color",
        "SHELL" to "/system/bin/sh",
        "EDITOR" to "vscodroid",
    ),
)

enum class ExtensionCompat(val label: String) {
    WORKS_NATIVE("Web / Pure JS"),
    ANDROID_ADAPTATION("Needs Adaptation"),
    NODE_REQUIRED("Requires Node.js"),
    NATIVE_UNSUPPORTED("Native Binary Req."),
    RESTRICTED("Proprietary / Restricted"),
}

data class ExtensionItem(
    val id: String,
    val name: String,
    val namespace: String,
    val version: String,
    val description: String,
    val source: String,
    val compatibility: ExtensionCompat,
    val installed: Boolean = false,
    val enabled: Boolean = true,
    val downloadCount: Long = 0L,
    val note: String = "",
)

data class TaskConfig(
    val label: String,
    val type: String, // "shell" | "process" | "diagnostics" | "test"
    val command: String,
    val description: String = "",
    val args: List<String> = emptyList(),
    val cwd: String? = null,
    val env: Map<String, String> = emptyMap(),
    val group: String? = null,
    val dependsOn: List<String> = emptyList(),
    val problemMatcher: List<String> = emptyList(),
    val timeoutSeconds: Int = 60,
    val isBuiltIn: Boolean = false,
)

enum class TaskRunStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    SUCCEEDED("Succeeded"),
    FAILED("Failed"),
    CANCELLED("Cancelled"),
    TIMED_OUT("Timed out"),
    UNSUPPORTED("Unsupported"),
}

data class TaskRunRecord(
    val id: String,
    val taskLabel: String,
    val commandLine: String,
    val status: TaskRunStatus,
    val startTimeMs: Long,
    val endTimeMs: Long? = null,
    val exitCode: Int? = null,
    val problemCount: Int = 0,
    val errorSummary: String = "",
    val executedSteps: List<String> = emptyList(),
) {
    val durationMs: Long get() = ((endTimeMs ?: System.currentTimeMillis()) - startTimeMs).coerceAtLeast(0L)
}

data class LaunchConfig(
    val name: String,
    val type: String,
    val program: String,
    val args: List<String> = emptyList(),
    val request: String = "launch",
    val cwd: String? = null,
    val env: Map<String, String> = emptyMap(),
    val stopOnEntry: Boolean = false,
)

data class DebugFrame(
    val functionName: String,
    val file: String,
    val line: Int,
    val locals: Map<String, String>,
)

enum class DebugMode(val label: String) {
    IDLE("Idle"),
    UNSUPPORTED("DAP Adapter Unavailable"),
    CONNECTING("Connecting to DAP"),
    ACTIVE("DAP Session Active"),
    STOPPED("Stopped"),
    ERROR("Debug Error"),
}

data class DebugState(
    val isRunning: Boolean = false,
    val mode: DebugMode = DebugMode.IDLE,
    val isDapSupported: Boolean = false,
    val adapterName: String = "",
    val configName: String = "",
    val currentLine: Int = 1,
    val callStack: List<DebugFrame> = emptyList(),
    val watchValues: Map<String, String> = emptyMap(),
    val traceLines: List<String> = emptyList(),
    val statusMessage: String = "",
)

enum class TestStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    PASSED("Passed"),
    FAILED("Failed"),
    NOT_RUN("Not run"),
    UNSUPPORTED("Unsupported"),
    CANCELLED("Cancelled"),
}

data class TestResultItem(
    val name: String,
    val file: String,
    val status: TestStatus,
    val durationMs: Long = 0L,
    val detail: String = "",
    val runner: String = "",
    val exitCode: Int? = null,
)

data class AiMessage(
    val id: String,
    val role: String, // "user" | "assistant"
    val content: String,
    val isPlaceholder: Boolean = false,
)

data class IdeSettings(
    val themeId: String = "dark_plus",
    val fontSizeSp: Int = 13,
    val tabSize: Int = 4,
    val wordWrap: Boolean = false,
    val showLineNumbers: Boolean = true,
    val showMinimap: Boolean = true,
    val autoSave: Boolean = true,
    val allowPreviewJs: Boolean = false,
    val activeWorkspaceName: String = "starter-android-app",
    val recentWorkspaces: List<String> = listOf("starter-android-app"),
)

data class IdeCommand(
    val id: String,
    val title: String,
    val category: String,
    val shortcut: String = "",
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Generating : AiUiState
    data class Error(val message: String) : AiUiState
}

data class IdeUiState(
    val settings: IdeSettings = IdeSettings(),
    val workspaces: List<String> = emptyList(),
    val fileTree: List<FileEntry> = emptyList(),
    val expandedFolders: Set<String> = setOf("src", ".vscode", "tests"),
    val openTabs: List<OpenTab> = emptyList(),
    val activeTabPath: String? = null,
    val splitTabPath: String? = null,
    val activeActivityTab: ActivityTab = ActivityTab.EXPLORER,
    val sidebarVisible: Boolean = true,
    val bottomPanelVisible: Boolean = true,
    val activeBottomTab: BottomTab = BottomTab.TERMINAL,
    val searchQuery: String = "",
    val searchCaseSensitive: Boolean = false,
    val searchResults: List<SearchHit> = emptyList(),
    val findVisible: Boolean = false,
    val findQuery: String = "",
    val replaceQuery: String = "",
    val diagnostics: List<Diagnostic> = emptyList(),
    val activeSymbols: List<CodeSymbol> = emptyList(),
    val gitState: GitState = GitState(),
    val commitMessage: String = "",
    val terminalSessions: List<TerminalSession> = emptyList(),
    val activeTerminalId: String = "",
    val outputLines: List<String> = emptyList(),
    val tasks: List<TaskConfig> = emptyList(),
    val selectedTaskLabel: String? = null,
    val taskLoadError: String? = null,
    val activeTaskRun: TaskRunRecord? = null,
    val taskHistory: List<TaskRunRecord> = emptyList(),
    val launchConfigs: List<LaunchConfig> = emptyList(),
    val availableTestRunners: List<String> = emptyList(),
    val testsRunning: Boolean = false,
    val debugState: DebugState = DebugState(),
    val testResults: List<TestResultItem> = emptyList(),
    val extensions: List<ExtensionItem> = emptyList(),
    val extensionQuery: String = "",
    val extensionLoading: Boolean = false,
    val extensionSourceNote: String = "Curated offline catalog",
    val aiMessages: List<AiMessage> = emptyList(),
    val aiState: AiUiState = AiUiState.Idle,
    val aiIncludeContext: Boolean = false,
    val ctrlActive: Boolean = false,
    val altActive: Boolean = false,
    val shiftActive: Boolean = false,
    val showCommandPalette: Boolean = false,
    val showQuickOpen: Boolean = false,
    val showSettings: Boolean = false,
    val showGoToLine: Boolean = false,
    val showDevTools: Boolean = false,
    val showWorkstationCenter: Boolean = false,
    val terminalRunning: Boolean = false,
    val useCrlf: Boolean = false,
    val activeToolTab: Int = 0, // 0=API Tester, 1=JSON/YAML, 2=Regex/Encode, 3=Snippets, 4=Runtimes
    val notebookRawMode: Boolean = false,
    val datasetRawMode: Boolean = false,
    val snackbarMessage: String? = null,
) {
    val activeTab: OpenTab? get() = openTabs.firstOrNull { it.relativePath == activeTabPath }
    val splitTab: OpenTab? get() = openTabs.firstOrNull { it.relativePath == splitTabPath }
    val activeTerminal: TerminalSession?
        get() = terminalSessions.firstOrNull { it.id == activeTerminalId } ?: terminalSessions.firstOrNull()
    val errorCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    val warningCount: Int get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
}
