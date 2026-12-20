package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import com.example.data.CodeFormatter
import com.example.data.ColabGitHubRef
import com.example.data.ColabIntegration
import com.example.data.DapAdapterRegistry
import com.example.data.DapEvent
import com.example.data.DapSession
import com.example.data.DatasetEngine
import com.example.data.DeviceEnvironmentReport
import com.example.data.DiagnosticsEngine
import com.example.data.DiffEngine
import com.example.data.ExecPolicyProbe
import com.example.data.ExtensionRepository
import com.example.data.GitBackendKind
import com.example.data.GitRepository
import com.example.data.GitService
import com.example.data.JupyterConnectionState
import com.example.data.JupyterRemoteClient
import com.example.data.JupyterServerConfig
import com.example.data.LanguageIntelligence
import com.example.data.LocalPersistentPythonKernel
import com.example.data.LspClient
import com.example.data.LspServerDescriptor
import com.example.data.NotebookCell
import com.example.data.NotebookEngine
import com.example.data.PlaceholderAiRepository
import com.example.data.ProcessCompat
import com.example.data.ProcessHandle
import com.example.data.PythonDependency
import com.example.data.RuntimeManager
import com.example.data.SettingsStore
import com.example.data.SymbolExtractor
import com.example.data.TaskRunner
import com.example.data.TerminalEngine
import com.example.data.ToolchainManager
import com.example.data.WorkspaceExporter
import com.example.data.WorkspaceRepository
import com.example.model.ActivityTab
import com.example.model.AiMessage
import com.example.model.AiUiState
import com.example.model.BottomTab
import com.example.model.DebugFrame
import com.example.model.DebugMode
import com.example.model.DebugState
import com.example.model.Diagnostic
import com.example.model.DiffLine
import com.example.model.IdeCommand
import com.example.model.IdeSettings
import com.example.model.IdeUiState
import com.example.model.LanguageId
import com.example.model.LaunchConfig
import com.example.model.OpenTab
import com.example.model.TaskConfig
import com.example.model.TaskRunRecord
import com.example.model.TaskRunStatus
import com.example.model.TerminalLine
import com.example.model.TerminalLineKind
import com.example.model.TerminalSession
import com.example.model.TestResultItem
import com.example.model.TestStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class IdeViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = SettingsStore(application)
    private val workspaceRepo = WorkspaceRepository.forContext(application)
    private val gitRepo = GitRepository(workspaceRepo)
    private val gitService = GitService()
    private val runtimeManager = RuntimeManager(
        runtimesRootDir = File(application.filesDir, "runtimes"),
        nativeLibDir = runCatching { File(application.applicationInfo.nativeLibraryDir) }.getOrNull(),
    )
    private val localPythonKernel = LocalPersistentPythonKernel()
    val jupyterRemoteClient = JupyterRemoteClient()
    private val terminalEngine = TerminalEngine(workspaceRepo, gitRepo)
    private val taskRunner = TaskRunner(workspaceRepo)
    private val extensionRepo = ExtensionRepository()
    val aiRepository: AiRepository = PlaceholderAiRepository()

    @Volatile private var activeTaskHandle: ProcessHandle? = null
    @Volatile private var activeTestHandle: ProcessHandle? = null
    @Volatile private var activeDapSession: DapSession? = null
    @Volatile private var activeDapProcess: Process? = null

    private val _uiState = MutableStateFlow(IdeUiState())
    val uiState: StateFlow<IdeUiState> = _uiState.asStateFlow()

    private val _toolchainReport = MutableStateFlow(
        DeviceEnvironmentReport("probing…", android.os.Build.VERSION.SDK_INT, 0L, 0L, emptyList())
    )
    val toolchainReport: StateFlow<DeviceEnvironmentReport> = _toolchainReport.asStateFlow()

    private val _execPolicyProbe = MutableStateFlow<ExecPolicyProbe?>(null)
    val execPolicyProbe: StateFlow<ExecPolicyProbe?> = _execPolicyProbe.asStateFlow()

    private val _gitBackend = MutableStateFlow(GitBackendKind.SNAPSHOT_FALLBACK)
    val gitBackend: StateFlow<GitBackendKind> = _gitBackend.asStateFlow()

    private val _workspaceSizeBytes = MutableStateFlow(0L)
    val workspaceSizeBytes: StateFlow<Long> = _workspaceSizeBytes.asStateFlow()

    val jupyterState: StateFlow<JupyterConnectionState> = jupyterRemoteClient.state

    private val _lspServers = MutableStateFlow<List<LspServerDescriptor>>(emptyList())
    val lspServers: StateFlow<List<LspServerDescriptor>> = _lspServers.asStateFlow()

    private val _pythonDependencies = MutableStateFlow<List<PythonDependency>>(emptyList())
    val pythonDependencies: StateFlow<List<PythonDependency>> = _pythonDependencies.asStateFlow()

    private val _pendingInsertText = MutableStateFlow<Pair<Long, String>?>(null)
    val pendingInsertText: StateFlow<Pair<Long, String>?> = _pendingInsertText.asStateFlow()

    private val _pendingJumpLine = MutableStateFlow<Pair<Long, Int>?>(null)
    val pendingJumpLine: StateFlow<Pair<Long, Int>?> = _pendingJumpLine.asStateFlow()

    private val initialCommands = listOf(
        IdeCommand("cmd_save", "File: Save Active File", "File", "Ctrl+S"),
        IdeCommand("cmd_save_all", "File: Save All", "File"),
        IdeCommand("cmd_new_file", "File: New File…", "File"),
        IdeCommand("cmd_quick_open", "Go to File…", "Navigation", "Ctrl+P"),
        IdeCommand("cmd_goto_line", "Go to Line…", "Navigation", "Ctrl+G"),
        IdeCommand("cmd_find", "Find / Replace in File", "Edit", "Ctrl+F"),
        IdeCommand("cmd_format", "Format Document", "Edit", "Shift+Alt+F"),
        IdeCommand("cmd_toggle_eol", "Change End of Line Sequence (LF/CRLF)", "Edit"),
        IdeCommand("cmd_undo", "Undo", "Edit", "Ctrl+Z"),
        IdeCommand("cmd_redo", "Redo", "Edit", "Ctrl+Y"),
        IdeCommand("cmd_toggle_sidebar", "View: Toggle Primary Side Bar", "View", "Ctrl+B"),
        IdeCommand("cmd_toggle_panel", "View: Toggle Bottom Panel", "View", "Ctrl+J"),
        IdeCommand("cmd_split", "View: Toggle Split Editor", "View"),
        IdeCommand("cmd_preview", "View: Toggle Markdown/HTML Preview", "View"),
        IdeCommand("cmd_diff", "Git: Toggle Diff vs HEAD", "Git"),
        IdeCommand("cmd_git_init", "Git: Initialize Repository", "Git"),
        IdeCommand("cmd_git_stage_all", "Git: Stage All Changes", "Git"),
        IdeCommand("cmd_git_merge", "Git: Merge Other Branch into Current", "Git"),
        IdeCommand("cmd_devtools", "Tools: Open Developer Tools", "Tools"),
        IdeCommand("cmd_api_tester", "Tools: HTTP API Tester", "Tools"),
        IdeCommand("cmd_json_tools", "Tools: JSON / YAML Tools", "Tools"),
        IdeCommand("cmd_regex_tools", "Tools: Regex, Base64, URL & SHA-256", "Tools"),
        IdeCommand("cmd_snippets", "Tools: Insert Code Snippet", "Tools"),
        IdeCommand("cmd_runtimes", "Tools: Inspect Device Runtimes & LSP", "Tools"),
        IdeCommand("cmd_workstation_center", "Workstation Center: Health, Gates & Kernels", "Tools"),
        IdeCommand("cmd_new_notebook", "Notebook: New Jupyter Notebook (.ipynb)", "Data Science"),
        IdeCommand("cmd_new_ml_notebook", "Notebook: New ML Experiment Starter", "Data Science"),
        IdeCommand("cmd_open_colab", "Colab: Open Google Colab in Browser", "Data Science"),
        IdeCommand("cmd_new_csv", "Dataset: Create Sample CSV Dataset", "Data Science"),
        IdeCommand("cmd_run_diag", "Tasks: Scan Workspace Diagnostics", "Tasks"),
        IdeCommand("cmd_run_tests", "Test: Run Workspace Tests", "Test"),
        IdeCommand("cmd_new_term", "Terminal: Create New Terminal", "Terminal"),
        IdeCommand("cmd_theme_dark", "Preferences: Theme — Dark+", "Theme"),
        IdeCommand("cmd_theme_tokyo", "Preferences: Theme — Tokyo Night", "Theme"),
        IdeCommand("cmd_theme_nord", "Preferences: Theme — Nord", "Theme"),
        IdeCommand("cmd_theme_onedark", "Preferences: Theme — One Dark Pro", "Theme"),
        IdeCommand("cmd_theme_hc", "Preferences: Theme — High Contrast Dark", "Theme"),
        IdeCommand("cmd_theme_light", "Preferences: Theme — Light+", "Theme"),
        IdeCommand("cmd_settings", "Preferences: Open Settings", "Preferences"),
    )

    val allCommands: List<IdeCommand> = initialCommands

    init {
        val loadedSettings = settingsStore.load()
        val workspaceRoot = workspaceRepo.ensureStarterWorkspace(loadedSettings.activeWorkspaceName)
        if (!gitRepo.isInitialized(workspaceRoot)) {
            gitRepo.init(workspaceRoot)
            gitRepo.stageAll(workspaceRoot)
            gitRepo.commit(workspaceRoot, "Initial workspace commit")
        }
        val firstTerminal = TerminalSession(
            id = "term-1",
            title = "sh #1",
            lines = listOf(
                TerminalLine("VSCodroid Shell — /${workspaceRoot.name}", TerminalLineKind.SYSTEM),
                TerminalLine("Type 'help' for built-ins or run Android /system/bin/sh commands.", TerminalLineKind.SYSTEM),
            ),
        )
        _uiState.update {
            it.copy(
                settings = loadedSettings,
                terminalSessions = listOf(firstTerminal),
                activeTerminalId = firstTerminal.id,
                extensions = extensionRepo.curatedCatalog(),
                aiMessages = listOf(
                    AiMessage(
                        id = "ai-welcome",
                        role = "assistant",
                        content = aiRepository.statusNotice,
                        isPlaceholder = true,
                    )
                ),
            )
        }
        reloadWorkspace(workspaceRoot, openDefaultFile = true)
        refreshToolchains()
    }

    fun refreshToolchains() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val report = ToolchainManager.probe(getApplication<Application>().filesDir)
            _toolchainReport.value = report
            _lspServers.value = LspClient.probeInstalledServers()
            _execPolicyProbe.value = runtimeManager.probeExecPolicy()
            val root = currentWorkspaceRoot()
            _gitBackend.value = gitService.activeBackend(root)
            _workspaceSizeBytes.value = runCatching {
                root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }.getOrDefault(0L)
        }
    }

    private fun currentWorkspaceRoot(): File =
        workspaceRepo.workspaceDir(_uiState.value.settings.activeWorkspaceName)

    fun reloadWorkspace(workspaceRoot: File = currentWorkspaceRoot(), openDefaultFile: Boolean = false) {
        val expanded = _uiState.value.expandedFolders
        val tree = workspaceRepo.buildFileTree(workspaceRoot, expanded)
        val workspaces = workspaceRepo.listWorkspaces()
        val backend = gitService.activeBackend(workspaceRoot)
        _gitBackend.value = backend
        val git = if (backend == GitBackendKind.JGIT) gitService.loadState(workspaceRoot) else gitRepo.loadState(workspaceRoot)
        val taskLoad = taskRunner.loadTasksWithDiagnostics(workspaceRoot)
        val launchLoad = taskRunner.loadLaunchConfigsWithDiagnostics(workspaceRoot)
        val detectedRunners = taskRunner.detectTestRunners(workspaceRoot).map { it.label }
        val diagnostics = scanAllDiagnostics(workspaceRoot)
        _pythonDependencies.value = DatasetEngine.parsePythonDependencies(workspaceRoot)

        _uiState.update { state ->
            val retainedSelection = state.selectedTaskLabel?.takeIf { sel ->
                taskLoad.tasks.any { it.label == sel }
            } ?: taskLoad.tasks.firstOrNull()?.label
            state.copy(
                workspaces = workspaces,
                fileTree = tree,
                gitState = git,
                tasks = taskLoad.tasks,
                selectedTaskLabel = retainedSelection,
                taskLoadError = taskLoad.error ?: launchLoad.error,
                launchConfigs = launchLoad.configs,
                availableTestRunners = detectedRunners,
                diagnostics = diagnostics,
            )
        }

        if (openDefaultFile) {
            val preferred = listOf("src/Main.kt", "app.py", "index.html", "README.md")
                .firstOrNull { File(workspaceRoot, it).isFile }
                ?: workspaceRepo.listAllFiles(workspaceRoot).firstOrNull()
            if (preferred != null) openFile(preferred)
        }
    }

    private fun scanAllDiagnostics(workspaceRoot: File): List<Diagnostic> {
        val all = mutableListOf<Diagnostic>()
        workspaceRepo.listAllFiles(workspaceRoot).take(50).forEach { rel ->
            val content = workspaceRepo.readFile(workspaceRoot, rel)
            val lang = LanguageId.fromFileName(rel)
            all.addAll(DiagnosticsEngine.analyzeFile(rel, content, lang))
        }
        return all
    }

    fun selectActivityTab(tab: ActivityTab) {
        _uiState.update { state ->
            if (state.activeActivityTab == tab && state.sidebarVisible) {
                state.copy(sidebarVisible = false)
            } else {
                state.copy(activeActivityTab = tab, sidebarVisible = true)
            }
        }
    }

    fun toggleSidebar() {
        _uiState.update { it.copy(sidebarVisible = !it.sidebarVisible) }
    }

    fun toggleBottomPanel(tab: BottomTab? = null) {
        _uiState.update { state ->
            if (tab != null) {
                if (state.activeBottomTab == tab && state.bottomPanelVisible) {
                    state.copy(bottomPanelVisible = false)
                } else {
                    state.copy(bottomPanelVisible = true, activeBottomTab = tab)
                }
            } else {
                state.copy(bottomPanelVisible = !state.bottomPanelVisible)
            }
        }
    }

    fun toggleFolder(relativePath: String) {
        val expanded = _uiState.value.expandedFolders.toMutableSet()
        if (!expanded.add(relativePath)) expanded.remove(relativePath)
        val tree = workspaceRepo.buildFileTree(currentWorkspaceRoot(), expanded)
        _uiState.update { it.copy(expandedFolders = expanded, fileTree = tree) }
    }

    fun openFile(relativePath: String, jumpToLine: Int? = null) {
        val root = currentWorkspaceRoot()
        val existing = _uiState.value.openTabs.firstOrNull { it.relativePath == relativePath }
        if (existing != null) {
            val symbols = SymbolExtractor.extract(existing.content, existing.language)
            _uiState.update { state ->
                state.copy(
                    activeTabPath = relativePath,
                    activeSymbols = symbols,
                    openTabs = if (jumpToLine != null) {
                        state.openTabs.map {
                            if (it.relativePath == relativePath) it.copy(cursorLine = jumpToLine, cursorCol = 1) else it
                        }
                    } else state.openTabs,
                )
            }
            if (jumpToLine != null) {
                _pendingJumpLine.value = System.nanoTime() to jumpToLine
            }
            return
        }
        val content = workspaceRepo.readFile(root, relativePath)
        val lang = LanguageId.fromFileName(relativePath)
        val tab = OpenTab(
            relativePath = relativePath,
            name = relativePath.substringAfterLast('/'),
            content = content,
            savedContent = content,
            language = lang,
            cursorLine = jumpToLine ?: 1,
        )
        val symbols = SymbolExtractor.extract(content, lang)
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs + tab,
                activeTabPath = relativePath,
                activeSymbols = symbols,
            )
        }
    }

    fun closeTab(relativePath: String) {
        _uiState.update { state ->
            val target = state.openTabs.firstOrNull { it.relativePath == relativePath }
            if (target != null && target.isDirty && state.settings.autoSave) {
                workspaceRepo.writeFile(currentWorkspaceRoot(), relativePath, target.content)
            }
            val remaining = state.openTabs.filterNot { it.relativePath == relativePath }
            val nextActive = if (state.activeTabPath == relativePath) remaining.lastOrNull()?.relativePath else state.activeTabPath
            val nextSplit = if (state.splitTabPath == relativePath) null else state.splitTabPath
            val activeTab = remaining.firstOrNull { it.relativePath == nextActive }
            state.copy(
                openTabs = remaining,
                activeTabPath = nextActive,
                splitTabPath = nextSplit,
                activeSymbols = activeTab?.let { SymbolExtractor.extract(it.content, it.language) }.orEmpty(),
            )
        }
        refreshDiagnosticsAndGit()
    }

    fun toggleSplitEditor() {
        _uiState.update { state ->
            if (state.splitTabPath != null) {
                state.copy(splitTabPath = null)
            } else {
                val other = state.openTabs.firstOrNull { it.relativePath != state.activeTabPath }?.relativePath
                    ?: state.activeTabPath
                state.copy(splitTabPath = other)
            }
        }
    }

    fun updateTabContent(relativePath: String, newContent: String, cursorLine: Int = 1, cursorCol: Int = 1) {
        val root = currentWorkspaceRoot()
        _uiState.update { state ->
            val updatedTabs = state.openTabs.map { tab ->
                if (tab.relativePath != relativePath) tab
                else {
                    val pushUndo = tab.content != newContent
                    val nextUndo = if (pushUndo) (tab.undoStack + tab.content).takeLast(60) else tab.undoStack
                    val saved = if (state.settings.autoSave) {
                        workspaceRepo.writeFile(root, relativePath, newContent)
                        newContent
                    } else tab.savedContent
                    tab.copy(
                        content = newContent,
                        savedContent = saved,
                        cursorLine = cursorLine,
                        cursorCol = cursorCol,
                        undoStack = nextUndo,
                        redoStack = if (pushUndo) emptyList() else tab.redoStack,
                    )
                }
            }
            val activeTab = updatedTabs.firstOrNull { it.relativePath == state.activeTabPath }
            val symbols = if (activeTab != null && activeTab.relativePath == relativePath) {
                SymbolExtractor.extract(newContent, activeTab.language)
            } else state.activeSymbols
            val fileDiags = activeTab?.let {
                DiagnosticsEngine.analyzeFile(it.relativePath, it.content, it.language)
            }.orEmpty()
            val otherDiags = state.diagnostics.filterNot { it.relativePath == relativePath }
            state.copy(
                openTabs = updatedTabs,
                activeSymbols = symbols,
                diagnostics = otherDiags + fileDiags,
                gitState = if (state.settings.autoSave) gitRepo.loadState(root) else state.gitState,
            )
        }
    }

    fun saveActiveFile() {
        val tab = _uiState.value.activeTab ?: return
        workspaceRepo.writeFile(currentWorkspaceRoot(), tab.relativePath, tab.content)
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == tab.relativePath) it.copy(savedContent = it.content) else it
                },
                snackbarMessage = "Saved ${tab.name}",
            )
        }
        refreshDiagnosticsAndGit()
    }

    fun saveAllFiles() {
        val root = currentWorkspaceRoot()
        _uiState.value.openTabs.forEach { tab ->
            if (tab.isDirty) workspaceRepo.writeFile(root, tab.relativePath, tab.content)
        }
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map { it.copy(savedContent = it.content) },
                snackbarMessage = "Saved all open files",
            )
        }
        refreshDiagnosticsAndGit()
    }

    fun undoActive() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.undoStack.isEmpty()) return
        val previous = tab.undoStack.last()
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == tab.relativePath) {
                        it.copy(
                            content = previous,
                            undoStack = it.undoStack.dropLast(1),
                            redoStack = (it.redoStack + it.content).takeLast(60),
                        )
                    } else it
                }
            )
        }
    }

    fun redoActive() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.redoStack.isEmpty()) return
        val next = tab.redoStack.last()
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == tab.relativePath) {
                        it.copy(
                            content = next,
                            undoStack = (it.undoStack + it.content).takeLast(60),
                            redoStack = it.redoStack.dropLast(1),
                        )
                    } else it
                }
            )
        }
    }

    fun formatActiveFile() {
        val tab = _uiState.value.activeTab ?: return
        val formatted = CodeFormatter.format(tab.content, tab.language, _uiState.value.settings.tabSize)
        if (formatted != tab.content) {
            updateTabContent(tab.relativePath, formatted, tab.cursorLine, tab.cursorCol)
            postMessage("Formatted ${tab.name}")
        } else {
            postMessage("${tab.name} is already formatted")
        }
    }

    fun applyQuickFix(diagnostic: Diagnostic) {
        openFile(diagnostic.relativePath, diagnostic.line)
        val tab = _uiState.value.openTabs.firstOrNull { it.relativePath == diagnostic.relativePath } ?: return
        val fixed = when (diagnostic.code) {
            "STYLE001" -> CodeFormatter.trimTrailingWhitespace(tab.content)
            "JSON001" -> CodeFormatter.format(tab.content, LanguageId.JSON, _uiState.value.settings.tabSize)
            else -> tab.content
        }
        if (fixed != tab.content) {
            updateTabContent(tab.relativePath, fixed, diagnostic.line, 1)
            postMessage("Applied quick fix: ${diagnostic.quickFixLabel ?: diagnostic.code}")
        }
    }

    fun insertSnippetAtEnd(snippet: String) {
        if (_uiState.value.activeTab == null) return
        _pendingInsertText.value = System.nanoTime() to snippet
    }

    fun consumePendingInsert() {
        _pendingInsertText.value = null
    }

    fun jumpToLine(line: Int) {
        val tab = _uiState.value.activeTab ?: return
        val maxLine = tab.content.count { it == '\n' } + 1
        val safeLine = line.coerceIn(1, maxLine)
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == tab.relativePath) it.copy(cursorLine = safeLine, cursorCol = 1) else it
                }
            )
        }
        _pendingJumpLine.value = System.nanoTime() to safeLine
    }

    fun consumePendingJumpLine() {
        _pendingJumpLine.value = null
    }

    fun toggleLineEndings() {
        val nextCrlf = !_uiState.value.useCrlf
        val tab = _uiState.value.activeTab
        if (tab != null) {
            val converted = LanguageIntelligence.convertLineEndings(tab.content, nextCrlf)
            if (converted != tab.content) {
                updateTabContent(tab.relativePath, converted, tab.cursorLine, tab.cursorCol)
            }
        }
        _uiState.update {
            it.copy(
                useCrlf = nextCrlf,
                snackbarMessage = "Line endings: ${if (nextCrlf) "CRLF" else "LF"}",
            )
        }
    }

    fun toggleDiffForActive() {
        val tab = _uiState.value.activeTab ?: return
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == tab.relativePath) it.copy(showDiff = !it.showDiff, showPreview = false) else it
                }
            )
        }
    }

    fun togglePreviewForActive() {
        val tab = _uiState.value.activeTab ?: return
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map {
                    if (it.relativePath == tab.relativePath) it.copy(showPreview = !it.showPreview, showDiff = false) else it
                }
            )
        }
    }

    fun toggleBreakpoint(relativePath: String, line: Int) {
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map { tab ->
                    if (tab.relativePath != relativePath) tab
                    else {
                        val next = tab.breakpoints.toMutableSet()
                        if (!next.add(line)) next.remove(line)
                        tab.copy(breakpoints = next)
                    }
                }
            )
        }
    }

    fun getDiffForTab(tab: OpenTab): List<com.example.model.DiffLine> {
        val root = currentWorkspaceRoot()
        val head = if (gitService.isRealGitRepo(root)) {
            gitService.headContent(root, tab.relativePath)
        } else {
            gitRepo.headContent(root, tab.relativePath)
        }
        return DiffEngine.diff(head, tab.content)
    }

    // Find & Replace
    fun setFindVisible(visible: Boolean) {
        _uiState.update { it.copy(findVisible = visible) }
    }

    fun setFindQuery(query: String) {
        _uiState.update { it.copy(findQuery = query) }
    }

    fun setReplaceQuery(query: String) {
        _uiState.update { it.copy(replaceQuery = query) }
    }

    fun replaceAllInActive() {
        val state = _uiState.value
        val tab = state.activeTab ?: return
        if (state.findQuery.isEmpty()) return
        val count = tab.content.split(state.findQuery).size - 1
        if (count > 0) {
            val replaced = tab.content.replace(state.findQuery, state.replaceQuery)
            updateTabContent(tab.relativePath, replaced, tab.cursorLine, tab.cursorCol)
            postMessage("Replaced $count occurrence(s)")
        } else {
            postMessage("No matches for '${state.findQuery}'")
        }
    }

    // Workspace Search
    fun updateSearchQuery(query: String) {
        val hits = workspaceRepo.searchInWorkspace(
            currentWorkspaceRoot(),
            query,
            _uiState.value.searchCaseSensitive,
        )
        _uiState.update { it.copy(searchQuery = query, searchResults = hits) }
    }

    fun toggleSearchCaseSensitive() {
        val next = !_uiState.value.searchCaseSensitive
        val hits = workspaceRepo.searchInWorkspace(currentWorkspaceRoot(), _uiState.value.searchQuery, next)
        _uiState.update { it.copy(searchCaseSensitive = next, searchResults = hits) }
    }

    // File CRUD
    fun createFile(relativePath: String) {
        val ok = runCatching {
            workspaceRepo.createFile(currentWorkspaceRoot(), relativePath, "")
        }.getOrDefault(false)
        if (ok) {
            reloadWorkspace()
            openFile(relativePath)
            postMessage("Created $relativePath")
        } else {
            postMessage("Could not create $relativePath")
        }
    }

    fun createFolder(relativePath: String) {
        val ok = runCatching {
            workspaceRepo.createDirectory(currentWorkspaceRoot(), relativePath)
        }.getOrDefault(false)
        if (ok) {
            _uiState.update { it.copy(expandedFolders = it.expandedFolders + relativePath) }
            reloadWorkspace()
            postMessage("Created folder $relativePath")
        } else {
            postMessage("Could not create folder $relativePath")
        }
    }

    fun deleteFileOrFolder(relativePath: String) {
        val ok = runCatching {
            workspaceRepo.deletePath(currentWorkspaceRoot(), relativePath)
        }.getOrDefault(false)
        if (ok) {
            closeTab(relativePath)
            reloadWorkspace()
            postMessage("Deleted $relativePath")
        }
    }

    fun switchWorkspace(name: String) {
        val root = workspaceRepo.ensureStarterWorkspace(name)
        val recent = (listOf(name) + _uiState.value.settings.recentWorkspaces).distinct().take(12)
        val nextSettings = _uiState.value.settings.copy(activeWorkspaceName = name, recentWorkspaces = recent)
        settingsStore.save(nextSettings)
        _uiState.update {
            it.copy(
                settings = nextSettings,
                openTabs = emptyList(),
                activeTabPath = null,
                splitTabPath = null,
            )
        }
        reloadWorkspace(root, openDefaultFile = true)
        postMessage("Opened workspace: $name")
    }

    fun createNewWorkspace(name: String, template: String) {
        val safe = name.trim().replace(Regex("[^a-zA-Z0-9._-]"), "-")
        if (safe.isBlank()) return
        workspaceRepo.createWorkspace(safe, template)
        switchWorkspace(safe)
    }

    fun importSafFolder(uri: Uri) {
        viewModelScope.launch {
            val imported = workspaceRepo.importFromSafTree(getApplication(), uri)
            if (imported != null) {
                switchWorkspace(imported.name)
                postMessage("Imported SAF folder: ${imported.name}")
            } else {
                postMessage("Unable to import folder")
            }
        }
    }

    // Git actions
    fun gitInit() {
        val state = gitRepo.init(currentWorkspaceRoot())
        _uiState.update { it.copy(gitState = state, snackbarMessage = "Initialized Git repository") }
    }

    fun gitToggleStage(relativePath: String, staged: Boolean) {
        val root = currentWorkspaceRoot()
        if (gitService.isRealGitRepo(root)) {
            if (staged) gitService.unstage(root, relativePath) else gitService.stage(root, relativePath)
            _uiState.update { it.copy(gitState = gitService.loadState(root)) }
        } else {
            if (staged) gitRepo.unstageFile(root, relativePath) else gitRepo.stageFile(root, relativePath)
            _uiState.update { it.copy(gitState = gitRepo.loadState(root)) }
        }
    }

    fun gitStageAll() {
        val root = currentWorkspaceRoot()
        if (gitService.isRealGitRepo(root)) {
            gitService.stageAll(root)
            _uiState.update { it.copy(gitState = gitService.loadState(root), snackbarMessage = "Staged all changes (JGit)") }
        } else {
            gitRepo.stageAll(root)
            _uiState.update { it.copy(gitState = gitRepo.loadState(root), snackbarMessage = "Staged all changes") }
        }
    }

    fun updateCommitMessage(msg: String) {
        _uiState.update { it.copy(commitMessage = msg) }
    }

    fun gitCommit() {
        val msg = _uiState.value.commitMessage
        val root = currentWorkspaceRoot()
        val isJgit = gitService.isRealGitRepo(root)
        val commit = if (isJgit) gitService.commit(root, msg) else gitRepo.commit(root, msg)
        if (commit != null) {
            val tag = if (isJgit) "[jgit]" else "[git-snapshot]"
            appendOutput("$tag Committed ${commit.hash}: ${commit.message}")
            _uiState.update {
                it.copy(
                    gitState = if (isJgit) gitService.loadState(root) else gitRepo.loadState(root),
                    commitMessage = "",
                    snackbarMessage = "Committed ${commit.hash}",
                )
            }
        } else {
            postMessage("Stage at least one file and enter a commit message")
        }
    }

    fun gitCreateBranch(name: String) {
        val root = currentWorkspaceRoot()
        if (gitService.isRealGitRepo(root)) {
            val res = gitService.createBranch(root, name)
            _uiState.update { it.copy(gitState = gitService.loadState(root), snackbarMessage = res.summary) }
        } else if (gitRepo.createBranch(root, name)) {
            _uiState.update { it.copy(gitState = gitRepo.loadState(root), snackbarMessage = "Switched to branch $name") }
        }
    }

    fun gitCheckoutBranch(name: String) {
        val root = currentWorkspaceRoot()
        if (gitService.isRealGitRepo(root)) {
            val res = gitService.checkout(root, name)
            reloadWorkspace(root)
            postMessage(res.summary)
        } else if (gitRepo.checkoutBranch(root, name)) {
            _uiState.update { it.copy(gitState = gitRepo.loadState(root), snackbarMessage = "Checked out $name") }
        }
    }

    fun gitStash() {
        val root = currentWorkspaceRoot()
        if (gitRepo.stash(root)) {
            reloadWorkspace(root)
            postMessage("Stashed working changes")
        } else {
            postMessage("Nothing to stash")
        }
    }

    fun gitPopStash() {
        val root = currentWorkspaceRoot()
        if (gitRepo.popStash(root)) {
            reloadWorkspace(root)
            postMessage("Restored stash")
        } else {
            postMessage("No stashes available")
        }
    }

    fun gitRestoreFile(relativePath: String) {
        val root = currentWorkspaceRoot()
        if (gitRepo.restoreFile(root, relativePath)) {
            val restored = workspaceRepo.readFile(root, relativePath)
            _uiState.update { state ->
                state.copy(
                    openTabs = state.openTabs.map {
                        if (it.relativePath == relativePath) it.copy(content = restored, savedContent = restored) else it
                    },
                    snackbarMessage = "Restored $relativePath from HEAD",
                )
            }
            reloadWorkspace(root)
        } else {
            postMessage("No HEAD snapshot found for $relativePath")
        }
    }

    fun gitMergeBranch(sourceBranch: String) {
        val root = currentWorkspaceRoot()
        val summary = if (gitService.isRealGitRepo(root)) {
            val res = gitService.merge(root, sourceBranch)
            appendOutput("[jgit] ${res.summary}")
            res.summary
        } else {
            val res = gitRepo.mergeBranch(root, sourceBranch)
            appendOutput("[git-snapshot] ${res.summary}")
            res.summary
        }
        reloadWorkspace(root)
        // Sync any open tabs modified by the merge
        _uiState.update { state ->
            state.copy(
                openTabs = state.openTabs.map { tab ->
                    val disk = runCatching { workspaceRepo.readFile(root, tab.relativePath) }.getOrDefault(tab.content)
                    if (disk != tab.content) tab.copy(content = disk, savedContent = disk) else tab
                },
                snackbarMessage = summary,
            )
        }
    }

    fun exportWorkspaceZip(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                WorkspaceExporter.exportToZip(getApplication(), currentWorkspaceRoot(), uri)
            }.onSuccess { count ->
                postMessage("Exported $count file(s) to ZIP backup")
            }.onFailure { err ->
                postMessage("ZIP export failed: ${err.message ?: "unknown error"}")
            }
        }
    }

    // Terminal
    fun createTerminalSession() {
        val count = _uiState.value.terminalSessions.size + 1
        val id = "term-${UUID.randomUUID().toString().take(6)}"
        val session = TerminalSession(
            id = id,
            title = "sh #$count",
            lines = listOf(TerminalLine("Started new shell session ($id)", TerminalLineKind.SYSTEM)),
        )
        _uiState.update {
            it.copy(
                terminalSessions = it.terminalSessions + session,
                activeTerminalId = id,
                bottomPanelVisible = true,
                activeBottomTab = BottomTab.TERMINAL,
            )
        }
    }

    fun selectTerminal(id: String) {
        _uiState.update { it.copy(activeTerminalId = id) }
    }

    fun closeTerminal(id: String) {
        _uiState.update { state ->
            if (state.terminalSessions.size <= 1) return@update state
            val next = state.terminalSessions.filterNot { it.id == id }
            state.copy(
                terminalSessions = next,
                activeTerminalId = if (state.activeTerminalId == id) next.last().id else state.activeTerminalId,
            )
        }
    }

    fun runTerminalCommand(rawCommand: String) {
        val active = _uiState.value.activeTerminal ?: return
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        val promptPrefix = if (active.cwdRelative.isBlank()) "$ " else "${active.cwdRelative} $ "
        viewModelScope.launch {
            _uiState.update { it.copy(terminalRunning = true) }
            val result = try {
                terminalEngine.execute(active, currentWorkspaceRoot(), cmd)
            } finally {
                _uiState.update { it.copy(terminalRunning = false) }
            }
            _uiState.update { state ->
                val updatedSessions = state.terminalSessions.map { s ->
                    if (s.id != active.id) s
                    else {
                        val baseLines = if (result.clearScreen) emptyList() else {
                            s.lines + TerminalLine("$promptPrefix$cmd", TerminalLineKind.INPUT) + result.lines
                        }
                        s.copy(
                            lines = baseLines.takeLast(500),
                            cwdRelative = result.updatedCwd ?: s.cwdRelative,
                            envVars = result.updatedEnv ?: s.envVars,
                            history = (s.history + cmd).takeLast(100),
                        )
                    }
                }
                state.copy(terminalSessions = updatedSessions)
            }
            if (result.workspaceMutated || result.gitMutated) {
                reloadWorkspace()
            }
        }
    }

    fun cancelTerminalCommand() {
        if (terminalEngine.cancelActiveProcess()) {
            _uiState.update { it.copy(terminalRunning = false, snackbarMessage = "Cancelled running command") }
        }
    }

    // Tasks, Debug & Testing
    fun selectTask(label: String) {
        _uiState.update { it.copy(selectedTaskLabel = label) }
    }

    fun reloadTasksConfig() {
        val root = currentWorkspaceRoot()
        val taskLoad = taskRunner.loadTasksWithDiagnostics(root)
        val launchLoad = taskRunner.loadLaunchConfigsWithDiagnostics(root)
        val runners = taskRunner.detectTestRunners(root).map { it.label }
        _uiState.update { state ->
            val selected = state.selectedTaskLabel?.takeIf { sel ->
                taskLoad.tasks.any { it.label == sel }
            } ?: taskLoad.tasks.firstOrNull()?.label
            state.copy(
                tasks = taskLoad.tasks,
                selectedTaskLabel = selected,
                taskLoadError = taskLoad.error ?: launchLoad.error,
                launchConfigs = launchLoad.configs,
                availableTestRunners = runners,
                snackbarMessage = taskLoad.error ?: launchLoad.error ?: "Reloaded ${taskLoad.tasks.size} task(s)",
            )
        }
    }

    fun clearOutput() {
        _uiState.update { it.copy(outputLines = emptyList()) }
    }

    fun runTask(task: TaskConfig) {
        if (activeTaskHandle != null) {
            postMessage("Another task is currently running. Stop it first.")
            return
        }
        val root = currentWorkspaceRoot()
        val allTasks = _uiState.value.tasks
        val handle = ProcessHandle()
        activeTaskHandle = handle
        val startRecord = TaskRunRecord(
            id = "run-${UUID.randomUUID().toString().take(8)}",
            taskLabel = task.label,
            commandLine = if (task.args.isEmpty()) task.command else "${task.command} ${task.args.joinToString(" ")}",
            status = TaskRunStatus.RUNNING,
            startTimeMs = System.currentTimeMillis(),
        )
        _uiState.update {
            it.copy(
                selectedTaskLabel = task.label,
                activeTaskRun = startRecord,
                bottomPanelVisible = true,
                activeBottomTab = BottomTab.OUTPUT,
            )
        }
        appendOutput("[task] Starting '${task.label}' (${task.type})…")
        appendTerminalStreamLine("[task] >>> ${task.label}", TerminalLineKind.SYSTEM)

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = taskRunner.executeTask(
                    workspaceRoot = root,
                    target = task,
                    allTasks = allTasks,
                    handle = handle,
                    onLogLine = { stream, line ->
                        val prefix = when (stream) {
                            "stderr" -> "[err] "
                            else -> ""
                        }
                        appendOutput("$prefix$line")
                        val termKind = when (stream) {
                            "stderr" -> TerminalLineKind.ERROR
                            "system" -> TerminalLineKind.SYSTEM
                            else -> TerminalLineKind.OUTPUT
                        }
                        appendTerminalStreamLine(line, termKind)
                    },
                    scanDiagnostics = { ws -> scanAllDiagnostics(ws) },
                )

                _uiState.update { state ->
                    val mergedDiagnostics = if (task.type == "diagnostics") {
                        result.diagnostics
                    } else if (result.diagnostics.isNotEmpty()) {
                        (result.diagnostics + state.diagnostics)
                            .distinctBy { "${it.relativePath}:${it.line}:${it.col}:${it.message}" }
                            .take(250)
                    } else {
                        state.diagnostics
                    }
                    val targetTab = when {
                        task.type == "diagnostics" -> BottomTab.PROBLEMS
                        task.type == "test" -> BottomTab.TESTS
                        result.diagnostics.isNotEmpty() && result.record.status == TaskRunStatus.FAILED -> BottomTab.PROBLEMS
                        else -> state.activeBottomTab
                    }
                    val summaryMsg = buildString {
                        append("Task '${task.label}': ${result.record.status.label}")
                        if (result.record.exitCode != null) append(" (exit ${result.record.exitCode})")
                        if (result.record.errorSummary.isNotBlank()) append(" — ${result.record.errorSummary}")
                    }
                    state.copy(
                        activeTaskRun = result.record,
                        taskHistory = (listOf(result.record) + state.taskHistory).take(20),
                        diagnostics = mergedDiagnostics,
                        activeBottomTab = targetTab,
                        snackbarMessage = summaryMsg,
                    )
                }
            } finally {
                activeTaskHandle = null
            }
        }
    }

    fun cancelActiveTask() {
        val handle = activeTaskHandle
        if (handle != null && handle.cancel()) {
            appendOutput("[task] Cancellation requested…")
            postMessage("Cancelling running task…")
        }
    }

    fun runAllTests() {
        if (activeTestHandle != null) {
            postMessage("Tests are already running.")
            return
        }
        val root = currentWorkspaceRoot()
        val handle = ProcessHandle()
        activeTestHandle = handle
        _uiState.update {
            it.copy(
                testsRunning = true,
                testResults = listOf(
                    TestResultItem(
                        name = "Detecting & running real test runners…",
                        file = root.name,
                        status = TestStatus.RUNNING,
                        detail = "Checking Gradle, Python pytest/unittest, and Node.js runners",
                        runner = "probe",
                    )
                ),
                bottomPanelVisible = true,
                activeBottomTab = BottomTab.TESTS,
            )
        }
        appendOutput("[test] Probing executable test runners in ${root.name}…")

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val runners = taskRunner.detectTestRunners(root).map { it.label }
                val results = taskRunner.runTests(
                    workspaceRoot = root,
                    handle = handle,
                    onLogLine = { stream, line ->
                        val prefix = if (stream == "stderr") "[err] " else ""
                        appendOutput("$prefix$line")
                    },
                )
                val passed = results.count { it.status == TestStatus.PASSED }
                val failed = results.count { it.status == TestStatus.FAILED }
                val notRun = results.count { it.status == TestStatus.NOT_RUN }
                val unsupported = results.count { it.status == TestStatus.UNSUPPORTED }
                val cancelled = results.count { it.status == TestStatus.CANCELLED }
                val summary = buildString {
                    append("$passed passed, $failed failed")
                    if (notRun > 0) append(", $notRun not run")
                    if (unsupported > 0) append(", $unsupported unsupported")
                    if (cancelled > 0) append(", $cancelled cancelled")
                }
                appendOutput("[test] Complete: $summary")
                _uiState.update {
                    it.copy(
                        testsRunning = false,
                        availableTestRunners = runners,
                        testResults = results,
                        snackbarMessage = "Tests: $summary",
                    )
                }
            } finally {
                activeTestHandle = null
                _uiState.update { it.copy(testsRunning = false) }
            }
        }
    }

    fun cancelTests() {
        val handle = activeTestHandle
        if (handle != null && handle.cancel()) {
            appendOutput("[test] Cancelling test run…")
            postMessage("Cancelling tests…")
        }
    }

    fun startDebugSession(config: LaunchConfig) {
        stopDebugSessionInternal(silent = true)
        val adapter = DapAdapterRegistry.findAdapterForType(config.type)
        if (adapter == null) {
            val installedList = DapAdapterRegistry.probeAdapters().filter { it.installed }.joinToString { it.displayName }
            val msg = if (installedList.isBlank()) {
                "Debugging UNSUPPORTED: no compatible DAP adapter binary installed for '${config.type}'. Install a supported adapter (e.g., debugpy, kotlin-debug-adapter, js-debug-adapter) to enable real stepping and breakpoints."
            } else {
                "Debugging UNSUPPORTED for '${config.type}'. Installed adapters: $installedList."
            }
            _uiState.update {
                it.copy(
                    bottomPanelVisible = true,
                    activeBottomTab = BottomTab.DEBUG_CONSOLE,
                    debugState = DebugState(
                        isRunning = false,
                        mode = DebugMode.UNSUPPORTED,
                        isDapSupported = false,
                        configName = config.name,
                        statusMessage = msg,
                        traceLines = listOf(
                            "[dap] UNSUPPORTED — static trace simulation disabled.",
                            "[dap] Requested config: '${config.name}' (type='${config.type}', program='${config.program}')",
                            "[dap] $msg",
                        ),
                    ),
                    snackbarMessage = "Debugging unsupported: no DAP adapter for '${config.type}'",
                )
            }
            appendOutput("[dap] $msg")
            return
        }

        val root = currentWorkspaceRoot()
        val tabBreakpoints = _uiState.value.openTabs
            .firstOrNull { it.relativePath == config.program }
            ?.breakpoints
            .orEmpty()

        _uiState.update {
            it.copy(
                bottomPanelVisible = true,
                activeBottomTab = BottomTab.DEBUG_CONSOLE,
                debugState = DebugState(
                    isRunning = false,
                    mode = DebugMode.CONNECTING,
                    isDapSupported = true,
                    adapterName = adapter.displayName,
                    configName = config.name,
                    statusMessage = "Connecting to ${adapter.displayName} (${adapter.path})…",
                    traceLines = listOf("[dap] Launching ${adapter.displayName}: ${adapter.path}"),
                ),
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pb = ProcessBuilder(listOf(adapter.path))
                    .directory(root)
                    .redirectErrorStream(false)
                pb.environment().putAll(config.env)
                val proc = pb.start()
                activeDapProcess = proc
                val session = DapSession(proc.inputStream, proc.outputStream, adapter.debugType)
                activeDapSession = session

                session.addEventListener { evt ->
                    when (evt) {
                        is DapEvent.Output -> appendDebugTrace("[${evt.category}] ${evt.text.trimEnd()}")
                        is DapEvent.Stopped -> {
                            appendDebugTrace("[dap] Stopped (${evt.reason}, thread ${evt.threadId})")
                            viewModelScope.launch(Dispatchers.IO) {
                                val frames = session.stackTrace(evt.threadId)
                                val top = frames.firstOrNull()
                                _uiState.update { st ->
                                    st.copy(
                                        debugState = st.debugState.copy(
                                            isRunning = true,
                                            mode = DebugMode.ACTIVE,
                                            currentLine = top?.line ?: st.debugState.currentLine,
                                            callStack = frames,
                                            statusMessage = "Paused (${evt.reason})",
                                        )
                                    )
                                }
                            }
                        }
                        is DapEvent.Exited -> appendDebugTrace("[dap] Debuggee exited with code ${evt.exitCode}")
                        is DapEvent.Terminated -> {
                            appendDebugTrace("[dap] Session terminated.")
                            _uiState.update { st ->
                                st.copy(
                                    debugState = st.debugState.copy(
                                        isRunning = false,
                                        mode = DebugMode.STOPPED,
                                        statusMessage = "Session terminated",
                                    )
                                )
                            }
                        }
                    }
                }

                val initRes = session.initialize()
                if (initRes.isFailure) {
                    throw initRes.exceptionOrNull() ?: IllegalStateException("DAP initialize failed")
                }
                val programAbs = File(root, config.program).canonicalPath
                val launchRes = session.launch(programAbs, config.args, root, config.stopOnEntry)
                if (launchRes.isFailure) {
                    throw launchRes.exceptionOrNull() ?: IllegalStateException("DAP launch failed")
                }
                if (tabBreakpoints.isNotEmpty()) {
                    session.setBreakpoints(programAbs, tabBreakpoints)
                }
                session.configurationDone()

                _uiState.update { st ->
                    st.copy(
                        debugState = st.debugState.copy(
                            isRunning = true,
                            mode = DebugMode.ACTIVE,
                            statusMessage = "Connected to ${adapter.displayName}",
                            traceLines = (st.debugState.traceLines + "[dap] Connected and running ${config.program}").takeLast(120),
                        )
                    )
                }
            } catch (e: Exception) {
                stopDebugSessionInternal(silent = true)
                val err = e.message ?: "Failed to connect DAP adapter"
                _uiState.update { st ->
                    st.copy(
                        debugState = DebugState(
                            isRunning = false,
                            mode = DebugMode.ERROR,
                            isDapSupported = true,
                            adapterName = adapter.displayName,
                            configName = config.name,
                            statusMessage = err,
                            traceLines = listOf("[dap] ERROR: $err"),
                        ),
                        snackbarMessage = "DAP error: $err",
                    )
                }
            }
        }
    }

    fun stepDebugLine() {
        val session = activeDapSession
        val debug = _uiState.value.debugState
        if (session == null || debug.mode != DebugMode.ACTIVE || !debug.isRunning) {
            postMessage("No active DAP debug session to step.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val res = session.next()
            if (res.isFailure) {
                appendDebugTrace("[dap] Step failed: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun stopDebugSession() {
        stopDebugSessionInternal(silent = false)
    }

    private fun stopDebugSessionInternal(silent: Boolean) {
        val session = activeDapSession
        val proc = activeDapProcess
        activeDapSession = null
        activeDapProcess = null
        if (session != null || proc != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { session?.disconnect() }
                proc?.let { runCatching { ProcessCompat.destroyForcibly(it) } }
            }
        }
        if (!silent) {
            _uiState.update {
                it.copy(
                    debugState = DebugState(
                        isRunning = false,
                        mode = DebugMode.STOPPED,
                        statusMessage = "Debug session stopped.",
                        traceLines = listOf("[dap] Session stopped."),
                    )
                )
            }
        }
    }

    private fun appendDebugTrace(line: String) {
        _uiState.update { st ->
            st.copy(
                debugState = st.debugState.copy(
                    traceLines = (st.debugState.traceLines + line).takeLast(120)
                )
            )
        }
    }

    private fun appendTerminalStreamLine(text: String, kind: TerminalLineKind) {
        _uiState.update { state ->
            val activeId = state.activeTerminal?.id ?: return@update state
            val updated = state.terminalSessions.map { s ->
                if (s.id != activeId) s else s.copy(lines = (s.lines + TerminalLine(text, kind)).takeLast(500))
            }
            state.copy(terminalSessions = updated)
        }
    }

    // Extensions (Open VSX)
    fun searchExtensions(query: String) {
        _uiState.update { it.copy(extensionQuery = query, extensionLoading = true) }
        viewModelScope.launch {
            val res = extensionRepo.searchOpenVsx(query)
            val installedIds = _uiState.value.extensions.filter { it.installed }.map { it.id }.toSet()
            val merged = res.items.map { item ->
                if (item.id in installedIds) item.copy(installed = true) else item
            }
            _uiState.update {
                it.copy(
                    extensions = merged,
                    extensionLoading = false,
                    extensionSourceNote = res.sourceNote,
                )
            }
        }
    }

    fun toggleInstallExtension(id: String) {
        _uiState.update { state ->
            state.copy(
                extensions = state.extensions.map {
                    if (it.id == id) it.copy(installed = !it.installed, enabled = true) else it
                }
            )
        }
    }

    fun toggleEnableExtension(id: String) {
        _uiState.update { state ->
            state.copy(
                extensions = state.extensions.map {
                    if (it.id == id) it.copy(enabled = !it.enabled) else it
                }
            )
        }
    }

    // AI Assistant (routed through AiRepository — labeled placeholder because Firebase declined)
    fun toggleAiIncludeContext() {
        _uiState.update { it.copy(aiIncludeContext = !it.aiIncludeContext) }
    }

    fun sendAiPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        val userMsg = AiMessage("u-${UUID.randomUUID()}", "user", trimmed)
        val includeCtx = _uiState.value.aiIncludeContext
        val active = if (includeCtx) _uiState.value.activeTab else null
        _uiState.update {
            it.copy(
                aiMessages = it.aiMessages + userMsg,
                aiState = AiUiState.Generating,
            )
        }
        viewModelScope.launch {
            val reply = aiRepository.ask(trimmed, active?.relativePath, active?.content)
            val botMsg = AiMessage(
                id = "a-${UUID.randomUUID()}",
                role = "assistant",
                content = reply,
                isPlaceholder = !aiRepository.isLiveProviderEnabled,
            )
            _uiState.update {
                it.copy(
                    aiMessages = it.aiMessages + botMsg,
                    aiState = AiUiState.Idle,
                )
            }
        }
    }

    // Jupyter Notebooks, Datasets & Google Colab Workflow
    fun toggleNotebookRawMode() = _uiState.update { it.copy(notebookRawMode = !it.notebookRawMode) }
    fun toggleDatasetRawMode() = _uiState.update { it.copy(datasetRawMode = !it.datasetRawMode) }

    fun createNotebook(name: String, mlTemplate: Boolean) {
        val safeBase = name.trim().ifBlank { if (mlTemplate) "ml_experiment" else "notebook" }
            .removeSuffix(".ipynb").replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val rel = "notebooks/$safeBase.ipynb"
        val nb = if (mlTemplate) NotebookEngine.createMlStarterNotebook() else NotebookEngine.createDefaultNotebook()
        val json = NotebookEngine.serialize(nb)
        workspaceRepo.writeFile(currentWorkspaceRoot(), rel, json)
        _uiState.update { it.copy(expandedFolders = it.expandedFolders + "notebooks", notebookRawMode = false) }
        reloadWorkspace()
        openFile(rel)
        postMessage("Created $rel")
    }

    fun createSampleDataset(name: String = "sample_metrics.csv") {
        val rel = "datasets/${name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
        val csv = """
            id,model,accuracy,loss,epochs
            1,LogReg,0.84,0.42,10
            2,RandomForest,0.91,0.29,50
            3,XGBoost,0.93,0.21,80
            4,MLP_Small,0.89,0.34,40
            5,SVM_RBF,0.88,,30
        """.trimIndent() + "\n"
        workspaceRepo.writeFile(currentWorkspaceRoot(), rel, csv)
        _uiState.update { it.copy(expandedFolders = it.expandedFolders + "datasets", datasetRawMode = false) }
        reloadWorkspace()
        openFile(rel)
        postMessage("Created $rel")
    }

    fun convertActivePyToNotebook() {
        val tab = _uiState.value.activeTab ?: run {
            postMessage("Open a .py file first to convert")
            return
        }
        val nb = NotebookEngine.fromPythonScript(tab.content)
        val outPath = tab.relativePath.substringBeforeLast('.') + ".ipynb"
        workspaceRepo.writeFile(currentWorkspaceRoot(), outPath, NotebookEngine.serialize(nb))
        _uiState.update { it.copy(notebookRawMode = false) }
        reloadWorkspace()
        openFile(outPath)
        postMessage("Converted to $outPath")
    }

    fun exportActiveNotebookToPy() {
        val tab = _uiState.value.activeTab ?: return
        val nb = NotebookEngine.parse(tab.content).getOrElse {
            postMessage("Cannot export invalid notebook JSON")
            return
        }
        val py = NotebookEngine.toPythonScript(nb)
        val outPath = tab.relativePath.substringBeforeLast('.') + ".py"
        workspaceRepo.writeFile(currentWorkspaceRoot(), outPath, py)
        reloadWorkspace()
        openFile(outPath)
        postMessage("Exported script to $outPath")
    }

    fun runNotebookCell(cell: NotebookCell) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.language != com.example.model.LanguageId.IPYNB) return
        val root = currentWorkspaceRoot()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val nb = NotebookEngine.parse(tab.content).getOrNull() ?: return@launch
            val nextCount = (nb.cells.mapNotNull { it.executionCount }.maxOrNull() ?: 0) + 1
            val updatedCell = if (jupyterRemoteClient.state.value.status == com.example.data.JupyterConnectionStatus.CONNECTED) {
                val res = jupyterRemoteClient.executeCell(cell.source, nextCount)
                cell.copy(executionCount = if (res.executionCount > 0) res.executionCount else nextCount, outputs = res.outputs)
            } else {
                val res = localPythonKernel.execute(cell.source, root)
                if (res.kernelBackend == "unavailable") {
                    NotebookEngine.executeCodeCellLocally(cell, nextCount, root)
                } else {
                    cell.copy(executionCount = res.executionCount, outputs = res.outputs)
                }
            }
            val updatedNb = nb.copy(cells = nb.cells.map { if (it.id == cell.id) updatedCell else it })
            val json = NotebookEngine.serialize(updatedNb)
            updateTabContent(tab.relativePath, json, tab.cursorLine, tab.cursorCol)
        }
    }

    fun runAllNotebookCells() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.language != com.example.model.LanguageId.IPYNB) return
        val root = currentWorkspaceRoot()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var nb = NotebookEngine.parse(tab.content).getOrNull() ?: return@launch
            var count = (nb.cells.mapNotNull { it.executionCount }.maxOrNull() ?: 0) + 1
            nb.cells.filter { it.type == com.example.data.NotebookCellType.CODE }.forEach { cell ->
                val done = if (jupyterRemoteClient.state.value.status == com.example.data.JupyterConnectionStatus.CONNECTED) {
                    val res = jupyterRemoteClient.executeCell(cell.source, count)
                    count++
                    cell.copy(executionCount = if (res.executionCount > 0) res.executionCount else count - 1, outputs = res.outputs)
                } else {
                    val res = localPythonKernel.execute(cell.source, root)
                    if (res.kernelBackend == "unavailable") {
                        NotebookEngine.executeCodeCellLocally(cell, count++, root)
                    } else {
                        count++
                        cell.copy(executionCount = res.executionCount, outputs = res.outputs)
                    }
                }
                nb = nb.copy(cells = nb.cells.map { if (it.id == cell.id) done else it })
            }
            updateTabContent(tab.relativePath, NotebookEngine.serialize(nb), tab.cursorLine, tab.cursorCol)
        }
    }

    val isLocalPythonKernelAlive: Boolean get() = localPythonKernel.isRunning

    fun initRealGitRepository() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val root = currentWorkspaceRoot()
            val res = gitService.init(root)
            if (res.ok) {
                gitService.stageAll(root)
                gitService.commit(root, "Initial commit (Eclipse JGit)")
                reloadWorkspace(root)
            }
            postMessage(res.summary)
        }
    }

    fun restartLocalPythonKernel() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val res = localPythonKernel.restart(currentWorkspaceRoot())
            postMessage(if (res.isSuccess) "Restarted persistent local Python 3 kernel" else "Local Python 3 unavailable: ${res.exceptionOrNull()?.message}")
        }
    }

    fun connectJupyterServer(url: String, token: String) {
        viewModelScope.launch {
            val res = jupyterRemoteClient.connect(JupyterServerConfig(url, token))
            res.onSuccess { kid -> postMessage("Connected to remote Jupyter kernel ${kid.take(8)}") }
                .onFailure { err -> postMessage("Jupyter error: ${err.message ?: "failed"}") }
        }
    }

    fun disconnectJupyterServer() {
        viewModelScope.launch {
            jupyterRemoteClient.disconnect()
            postMessage("Disconnected from remote Jupyter server")
        }
    }

    fun interruptJupyterKernel() {
        viewModelScope.launch {
            val res = jupyterRemoteClient.interruptKernel()
            postMessage(if (res.isSuccess) "Interrupt sent to remote kernel" else "Interrupt failed: ${res.exceptionOrNull()?.message}")
        }
    }

    fun restartJupyterKernel() {
        viewModelScope.launch {
            val res = jupyterRemoteClient.restartKernel()
            postMessage(if (res.isSuccess) "Remote kernel restarted" else "Restart failed: ${res.exceptionOrNull()?.message}")
        }
    }

    fun importGitHubNotebook(owner: String, repo: String, branch: String, path: String) {
        viewModelScope.launch {
            val ref = ColabGitHubRef(owner, repo, branch, path)
            val res = ColabIntegration.fetchPublicGitHubNotebook(ref)
            res.onSuccess { json ->
                val fileName = path.substringAfterLast('/').ifBlank { "imported.ipynb" }
                val rel = "notebooks/$fileName"
                workspaceRepo.writeFile(currentWorkspaceRoot(), rel, json)
                _uiState.update { it.copy(expandedFolders = it.expandedFolders + "notebooks", notebookRawMode = false) }
                reloadWorkspace()
                openFile(rel)
                postMessage("Imported $rel from GitHub")
            }.onFailure { err ->
                postMessage("GitHub import failed: ${err.message ?: "error"}")
            }
        }
    }

    fun openExternalBrowserUrl(url: String) {
        val ok = ColabIntegration.openExternalBrowser(getApplication(), url)
        if (!ok) postMessage("Could not open browser URL")
    }

    fun runLocalAiHelper(kind: String) {
        val active = _uiState.value.activeTab
        val content = when (kind) {
            "explain" -> if (active == null) {
                "[Local Static Analysis] Open a file first to inspect its symbols and structure."
            } else {
                LanguageIntelligence.localExplainFile(active.relativePath, active.content, active.language)
            }
            "review" -> LanguageIntelligence.localReviewDiagnostics(_uiState.value.diagnostics)
            "test" -> if (active == null) {
                "[Local Test Template] Open a file first to draft a test skeleton."
            } else {
                LanguageIntelligence.localDraftTestSkeleton(active.relativePath, active.content, active.language)
            }
            "diff" -> if (active == null) {
                "[Local Diff Summary] Open a file first to summarize changes vs HEAD."
            } else {
                LanguageIntelligence.localSummarizeDiff(active.relativePath, getDiffForTab(active))
            }
            else -> "[Local Helper] Unknown helper action."
        }
        val msg = AiMessage(
            id = "local-${UUID.randomUUID()}",
            role = "assistant",
            content = content,
            isPlaceholder = false,
        )
        _uiState.update { it.copy(aiMessages = it.aiMessages + msg) }
    }

    // Modifier keys for extra key row
    fun toggleCtrl() = _uiState.update { it.copy(ctrlActive = !it.ctrlActive) }
    fun toggleAlt() = _uiState.update { it.copy(altActive = !it.altActive) }
    fun toggleShift() = _uiState.update { it.copy(shiftActive = !it.shiftActive) }

    // Modals & Settings
    fun setShowCommandPalette(show: Boolean) = _uiState.update { it.copy(showCommandPalette = show, showQuickOpen = false) }
    fun setShowQuickOpen(show: Boolean) = _uiState.update { it.copy(showQuickOpen = show, showCommandPalette = false) }
    fun setShowSettings(show: Boolean) = _uiState.update { it.copy(showSettings = show) }
    fun setShowGoToLine(show: Boolean) = _uiState.update { it.copy(showGoToLine = show) }
    fun setShowDevTools(show: Boolean) = _uiState.update { it.copy(showDevTools = show) }
    fun setShowWorkstationCenter(show: Boolean) = _uiState.update {
        if (show) refreshToolchains()
        it.copy(showWorkstationCenter = show)
    }
    fun setActiveToolTab(tab: Int) = _uiState.update { it.copy(activeToolTab = tab.coerceIn(0, 4)) }
    fun clearSnackbar() = _uiState.update { it.copy(snackbarMessage = null) }

    fun updateSettings(transform: (IdeSettings) -> IdeSettings) {
        val next = transform(_uiState.value.settings)
        settingsStore.save(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun executeCommand(commandId: String) {
        _uiState.update { it.copy(showCommandPalette = false) }
        when (commandId) {
            "cmd_save" -> saveActiveFile()
            "cmd_save_all" -> saveAllFiles()
            "cmd_new_file" -> createFile("untitled_${System.currentTimeMillis() % 1000}.kt")
            "cmd_quick_open" -> setShowQuickOpen(true)
            "cmd_goto_line" -> setShowGoToLine(true)
            "cmd_find" -> setFindVisible(!_uiState.value.findVisible)
            "cmd_format" -> formatActiveFile()
            "cmd_toggle_eol" -> toggleLineEndings()
            "cmd_undo" -> undoActive()
            "cmd_redo" -> redoActive()
            "cmd_toggle_sidebar" -> toggleSidebar()
            "cmd_toggle_panel" -> toggleBottomPanel()
            "cmd_split" -> toggleSplitEditor()
            "cmd_preview" -> togglePreviewForActive()
            "cmd_diff" -> toggleDiffForActive()
            "cmd_git_init" -> gitInit()
            "cmd_git_stage_all" -> gitStageAll()
            "cmd_git_merge" -> {
                val git = _uiState.value.gitState
                val other = git.branches.firstOrNull { it != git.currentBranch }
                if (other != null) gitMergeBranch(other) else postMessage("Create another branch before merging")
            }
            "cmd_devtools" -> _uiState.update { it.copy(showDevTools = true) }
            "cmd_api_tester" -> _uiState.update { it.copy(showDevTools = true, activeToolTab = 0) }
            "cmd_json_tools" -> _uiState.update { it.copy(showDevTools = true, activeToolTab = 1) }
            "cmd_regex_tools" -> _uiState.update { it.copy(showDevTools = true, activeToolTab = 2) }
            "cmd_snippets" -> _uiState.update { it.copy(showDevTools = true, activeToolTab = 3) }
            "cmd_runtimes" -> {
                refreshToolchains()
                _uiState.update { it.copy(showDevTools = true, activeToolTab = 4) }
            }
            "cmd_workstation_center" -> setShowWorkstationCenter(true)
            "cmd_new_notebook" -> createNotebook("notebook", mlTemplate = false)
            "cmd_new_ml_notebook" -> createNotebook("ml_experiment", mlTemplate = true)
            "cmd_open_colab" -> openExternalBrowserUrl(ColabIntegration.COLAB_HOME_URL)
            "cmd_new_csv" -> createSampleDataset()
            "cmd_run_diag" -> runTask(TaskConfig("Scan Diagnostics", "diagnostics", "scan"))
            "cmd_run_tests" -> runAllTests()
            "cmd_new_term" -> createTerminalSession()
            "cmd_theme_dark" -> updateSettings { it.copy(themeId = "dark_plus") }
            "cmd_theme_tokyo" -> updateSettings { it.copy(themeId = "tokyo_night") }
            "cmd_theme_nord" -> updateSettings { it.copy(themeId = "nord") }
            "cmd_theme_onedark" -> updateSettings { it.copy(themeId = "one_dark") }
            "cmd_theme_hc" -> updateSettings { it.copy(themeId = "high_contrast") }
            "cmd_theme_light" -> updateSettings { it.copy(themeId = "light_plus") }
            "cmd_settings" -> setShowSettings(true)
        }
    }

    fun listAllWorkspaceFiles(): List<String> = workspaceRepo.listAllFiles(currentWorkspaceRoot())

    fun persistOnStop() {
        val root = currentWorkspaceRoot()
        _uiState.value.openTabs.filter { it.isDirty }.forEach {
            workspaceRepo.writeFile(root, it.relativePath, it.content)
        }
        settingsStore.save(_uiState.value.settings)
    }

    private fun refreshDiagnosticsAndGit() {
        val root = currentWorkspaceRoot()
        _uiState.update {
            it.copy(
                diagnostics = scanAllDiagnostics(root),
                gitState = gitRepo.loadState(root),
            )
        }
    }

    private fun appendOutput(line: String) {
        _uiState.update { it.copy(outputLines = (it.outputLines + line).takeLast(200)) }
    }

    private fun postMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    override fun onCleared() {
        super.onCleared()
        activeTaskHandle?.cancel()
        activeTestHandle?.cancel()
        runCatching { activeDapSession?.close() }
        activeDapProcess?.let { runCatching { ProcessCompat.destroyForcibly(it) } }
        localPythonKernel.stop()
    }
}
