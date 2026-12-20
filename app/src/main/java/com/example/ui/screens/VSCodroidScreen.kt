package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ActivityTab
import com.example.model.BottomTab
import com.example.ui.components.ActivityBar
import com.example.ui.components.BottomPanel
import com.example.ui.components.CommandPaletteDialog
import com.example.ui.components.DevToolsDialog
import com.example.ui.components.EditorPane
import com.example.ui.components.ExtraKeyRow
import com.example.ui.components.GoToLineDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.components.StatusBar
import com.example.ui.components.TopCommandBar
import com.example.ui.components.WorkstationCenterDialog
import com.example.ui.theme.LocalIdeColors
import com.example.ui.theme.VSCodroidTheme
import com.example.ui.theme.idePaletteById
import com.example.viewmodel.IdeViewModel

@Composable
fun VSCodroidScreen(
    viewModel: IdeViewModel,
    onRequestSafFolder: () -> Unit,
    onRequestExportZip: (String) -> Unit,
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val toolchainReport = viewModel.toolchainReport.collectAsStateWithLifecycle().value
    val execPolicyProbe = viewModel.execPolicyProbe.collectAsStateWithLifecycle().value
    val gitBackend = viewModel.gitBackend.collectAsStateWithLifecycle().value
    val workspaceSizeBytes = viewModel.workspaceSizeBytes.collectAsStateWithLifecycle().value
    val jupyterState = viewModel.jupyterState.collectAsStateWithLifecycle().value
    val lspServers = viewModel.lspServers.collectAsStateWithLifecycle().value
    val pythonDependencies = viewModel.pythonDependencies.collectAsStateWithLifecycle().value
    val pythonAvailable = remember(toolchainReport) {
        toolchainReport.tools.any { it.command == "python3" && it.installed }
    }
    val pendingInsert = viewModel.pendingInsertText.collectAsStateWithLifecycle().value
    val pendingJumpLine = viewModel.pendingJumpLine.collectAsStateWithLifecycle().value
    val palette = idePaletteById(state.settings.themeId)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Proper Android back behavior for overlays, drawer, and bottom panel
    BackHandler(
        enabled = state.showCommandPalette || state.showQuickOpen || state.showSettings ||
            state.showGoToLine || state.showDevTools || state.showWorkstationCenter || state.findVisible
    ) {
        when {
            state.showCommandPalette -> viewModel.setShowCommandPalette(false)
            state.showQuickOpen -> viewModel.setShowQuickOpen(false)
            state.showSettings -> viewModel.setShowSettings(false)
            state.showGoToLine -> viewModel.setShowGoToLine(false)
            state.showDevTools -> viewModel.setShowDevTools(false)
            state.showWorkstationCenter -> viewModel.setShowWorkstationCenter(false)
            state.findVisible -> viewModel.setFindVisible(false)
        }
    }

    VSCodroidTheme(palette = palette) {
        val c = LocalIdeColors.current
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = c.editorBg,
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.isCtrlPressed) {
                        when {
                            event.key == Key.P && event.isShiftPressed -> {
                                viewModel.setShowCommandPalette(true); true
                            }
                            event.key == Key.P -> {
                                viewModel.setShowQuickOpen(true); true
                            }
                            event.key == Key.G -> {
                                viewModel.setShowGoToLine(true); true
                            }
                            event.key == Key.S -> {
                                viewModel.saveActiveFile(); true
                            }
                            event.key == Key.F -> {
                                viewModel.setFindVisible(!state.findVisible); true
                            }
                            event.key == Key.B -> {
                                viewModel.toggleSidebar(); true
                            }
                            event.key == Key.J -> {
                                viewModel.toggleBottomPanel(); true
                            }
                            event.key == Key.Z -> {
                                viewModel.undoActive(); true
                            }
                            event.key == Key.Y -> {
                                viewModel.redoActive(); true
                            }
                            else -> false
                        }
                    } else false
                },
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.editorBg)
                    .padding(innerPadding)
                    .imePadding(),
            ) {
                val isWide = maxWidth >= 680.dp
                val sidebarWidth = if (isWide) 268.dp else 238.dp
                val bottomPanelHeight = if (isWide) 220.dp else 196.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    // Top Command Bar
                    TopCommandBar(
                        workspaceName = state.settings.activeWorkspaceName,
                        activeFileName = state.activeTab?.name,
                        onToggleSidebar = viewModel::toggleSidebar,
                        onOpenQuickOpen = { viewModel.setShowQuickOpen(true) },
                        onOpenCommandPalette = { viewModel.setShowCommandPalette(true) },
                        onToggleSplit = viewModel::toggleSplitEditor,
                        onToggleTerminal = { viewModel.toggleBottomPanel(BottomTab.TERMINAL) },
                        onRunDiagnostics = { viewModel.executeCommand("cmd_run_diag") },
                        onOpenDevTools = { viewModel.setShowDevTools(true) },
                        onOpenWorkstationCenter = { viewModel.setShowWorkstationCenter(true) },
                    )
                    HorizontalDivider(thickness = 1.dp, color = c.border)

                    // Main Workbench Row (Activity Bar + Sidebar + Editor/Panel)
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        ActivityBar(
                            activeTab = state.activeActivityTab,
                            sidebarVisible = state.sidebarVisible,
                            gitChangeCount = state.gitState.changes.size,
                            onSelectTab = viewModel::selectActivityTab,
                            onOpenSettings = { viewModel.setShowSettings(true) },
                        )
                        VerticalDivider(thickness = 1.dp, color = c.border)

                        AnimatedVisibility(visible = state.sidebarVisible && isWide) {
                            Row(modifier = Modifier.fillMaxHeight()) {
                                SidebarPanel(
                                    state = state,
                                    aiNotice = viewModel.aiRepository.statusNotice,
                                    onToggleFolder = viewModel::toggleFolder,
                                    onOpenFile = viewModel::openFile,
                                    onCreateFile = viewModel::createFile,
                                    onCreateFolder = viewModel::createFolder,
                                    onDeletePath = viewModel::deleteFileOrFolder,
                                    onCreateWorkspace = viewModel::createNewWorkspace,
                                    onSwitchWorkspace = viewModel::switchWorkspace,
                                    onImportSafFolder = onRequestSafFolder,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onToggleCaseSensitive = viewModel::toggleSearchCaseSensitive,
                                    onGitInit = viewModel::gitInit,
                                    onGitToggleStage = viewModel::gitToggleStage,
                                    onGitStageAll = viewModel::gitStageAll,
                                    onCommitMessageChange = viewModel::updateCommitMessage,
                                    onGitCommit = viewModel::gitCommit,
                                    onGitCreateBranch = viewModel::gitCreateBranch,
                                    onGitCheckoutBranch = viewModel::gitCheckoutBranch,
                                    onGitMergeBranch = viewModel::gitMergeBranch,
                                    onGitRestoreFile = viewModel::gitRestoreFile,
                                    onGitStash = viewModel::gitStash,
                                    onGitPopStash = viewModel::gitPopStash,
                                    onRunTask = viewModel::runTask,
                                    onStartDebug = viewModel::startDebugSession,
                                    onRunTests = viewModel::runAllTests,
                                    onSearchExtensions = viewModel::searchExtensions,
                                    onToggleInstallExtension = viewModel::toggleInstallExtension,
                                    onToggleEnableExtension = viewModel::toggleEnableExtension,
                                    onSendAiPrompt = viewModel::sendAiPrompt,
                                    onToggleAiContext = viewModel::toggleAiIncludeContext,
                                    onRunLocalHelper = viewModel::runLocalAiHelper,
                                    pythonDependencies = pythonDependencies,
                                    lspServers = lspServers,
                                    pythonAvailable = pythonAvailable,
                                    onCreateNotebook = viewModel::createNotebook,
                                    onCreateSampleDataset = { viewModel.createSampleDataset() },
                                    onConvertActivePyToNotebook = viewModel::convertActivePyToNotebook,
                                    onOpenColabUrl = viewModel::openExternalBrowserUrl,
                                    onImportGitHubNotebook = viewModel::importGitHubNotebook,
                                    onSelectTask = viewModel::selectTask,
                                    onCancelTask = viewModel::cancelActiveTask,
                                    onReloadTasks = viewModel::reloadTasksConfig,
                                    onCancelTests = viewModel::cancelTests,
                                    modifier = Modifier.width(sidebarWidth),
                                )
                                VerticalDivider(thickness = 1.dp, color = c.border)
                            }
                        }

                        // Compact overlay sidebar + Editor column
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                // Editor group (single or split)
                                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    EditorPane(
                                        openTabs = state.openTabs,
                                        activeTab = state.activeTab,
                                        settings = state.settings,
                                        findVisible = state.findVisible,
                                        findQuery = state.findQuery,
                                        replaceQuery = state.replaceQuery,
                                        workspaceName = state.settings.activeWorkspaceName,
                                        recentWorkspaces = state.settings.recentWorkspaces,
                                        diffProvider = viewModel::getDiffForTab,
                                        onSelectTab = { viewModel.openFile(it) },
                                        onCloseTab = viewModel::closeTab,
                                        onContentChange = viewModel::updateTabContent,
                                        onToggleBreakpoint = viewModel::toggleBreakpoint,
                                        onUndo = viewModel::undoActive,
                                        onRedo = viewModel::redoActive,
                                        onSave = viewModel::saveActiveFile,
                                        onFormat = viewModel::formatActiveFile,
                                        onToggleFind = { viewModel.setFindVisible(!state.findVisible) },
                                        onFindQueryChange = viewModel::setFindQuery,
                                        onReplaceQueryChange = viewModel::setReplaceQuery,
                                        onReplaceAll = viewModel::replaceAllInActive,
                                        onToggleDiff = viewModel::toggleDiffForActive,
                                        onTogglePreview = viewModel::togglePreviewForActive,
                                        onCreateNewFile = { viewModel.executeCommand("cmd_new_file") },
                                        onOpenQuickOpen = { viewModel.setShowQuickOpen(true) },
                                        onOpenSafFolder = onRequestSafFolder,
                                        onOpenTerminal = { viewModel.toggleBottomPanel(BottomTab.TERMINAL) },
                                        onSwitchWorkspace = viewModel::switchWorkspace,
                                        pendingInsert = pendingInsert,
                                        onConsumeInsert = viewModel::consumePendingInsert,
                                        pendingJumpLine = pendingJumpLine,
                                        onConsumeJumpLine = viewModel::consumePendingJumpLine,
                                        notebookRawMode = state.notebookRawMode,
                                        datasetRawMode = state.datasetRawMode,
                                        pythonKernelAvailable = pythonAvailable,
                                        onToggleNotebookRaw = viewModel::toggleNotebookRawMode,
                                        onToggleDatasetRaw = viewModel::toggleDatasetRawMode,
                                        onRunNotebookCell = viewModel::runNotebookCell,
                                        onRunAllNotebookCells = viewModel::runAllNotebookCells,
                                        onExportNotebookToPy = viewModel::exportActiveNotebookToPy,
                                        onOpenColab = { viewModel.openExternalBrowserUrl(com.example.data.ColabIntegration.COLAB_HOME_URL) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    val splitTab = state.splitTab
                                    if (splitTab != null && isWide) {
                                        VerticalDivider(thickness = 1.dp, color = c.border)
                                        EditorPane(
                                            openTabs = state.openTabs,
                                            activeTab = splitTab,
                                            settings = state.settings,
                                            findVisible = false,
                                            findQuery = "",
                                            replaceQuery = "",
                                            workspaceName = state.settings.activeWorkspaceName,
                                            recentWorkspaces = state.settings.recentWorkspaces,
                                            diffProvider = viewModel::getDiffForTab,
                                            onSelectTab = { viewModel.openFile(it) },
                                            onCloseTab = { viewModel.toggleSplitEditor() },
                                            onContentChange = viewModel::updateTabContent,
                                            onToggleBreakpoint = viewModel::toggleBreakpoint,
                                            onUndo = viewModel::undoActive,
                                            onRedo = viewModel::redoActive,
                                            onSave = viewModel::saveActiveFile,
                                            onFormat = viewModel::formatActiveFile,
                                            onToggleFind = {},
                                            onFindQueryChange = {},
                                            onReplaceQueryChange = {},
                                            onReplaceAll = {},
                                            onToggleDiff = viewModel::toggleDiffForActive,
                                            onTogglePreview = viewModel::togglePreviewForActive,
                                            onCreateNewFile = {},
                                            onOpenQuickOpen = {},
                                            onOpenSafFolder = onRequestSafFolder,
                                            onOpenTerminal = {},
                                            onSwitchWorkspace = viewModel::switchWorkspace,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = state.bottomPanelVisible) {
                                    BottomPanel(
                                        activeTab = state.activeBottomTab,
                                        terminalSessions = state.terminalSessions,
                                        activeTerminal = state.activeTerminal,
                                        terminalRunning = state.terminalRunning,
                                        diagnostics = state.diagnostics,
                                        outputLines = state.outputLines,
                                        debugState = state.debugState,
                                        testResults = state.testResults,
                                        onSelectTab = { viewModel.toggleBottomPanel(it) },
                                        onClosePanel = viewModel::toggleBottomPanel,
                                        onRunCommand = viewModel::runTerminalCommand,
                                        onCancelCommand = viewModel::cancelTerminalCommand,
                                        onNewTerminal = viewModel::createTerminalSession,
                                        onSelectTerminal = viewModel::selectTerminal,
                                        onCloseTerminal = viewModel::closeTerminal,
                                        onSelectDiagnostic = { d -> viewModel.openFile(d.relativePath, d.line) },
                                        onQuickFix = viewModel::applyQuickFix,
                                        onStepDebug = viewModel::stepDebugLine,
                                        onStopDebug = viewModel::stopDebugSession,
                                        onRunTests = viewModel::runAllTests,
                                        activeTaskRun = state.activeTaskRun,
                                        testsRunning = state.testsRunning,
                                        onCancelTask = viewModel::cancelActiveTask,
                                        onClearOutput = viewModel::clearOutput,
                                        onCancelTests = viewModel::cancelTests,
                                        modifier = Modifier.height(bottomPanelHeight),
                                    )
                                }
                            }

                            // Compact phone sidebar drawer overlay
                            if (state.sidebarVisible && !isWide) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    SidebarPanel(
                                        state = state,
                                        aiNotice = viewModel.aiRepository.statusNotice,
                                        onToggleFolder = viewModel::toggleFolder,
                                        onOpenFile = { path, line ->
                                            viewModel.openFile(path, line)
                                            viewModel.toggleSidebar()
                                        },
                                        onCreateFile = viewModel::createFile,
                                        onCreateFolder = viewModel::createFolder,
                                        onDeletePath = viewModel::deleteFileOrFolder,
                                        onCreateWorkspace = viewModel::createNewWorkspace,
                                        onSwitchWorkspace = {
                                            viewModel.switchWorkspace(it)
                                            viewModel.toggleSidebar()
                                        },
                                        onImportSafFolder = onRequestSafFolder,
                                        onSearchQueryChange = viewModel::updateSearchQuery,
                                        onToggleCaseSensitive = viewModel::toggleSearchCaseSensitive,
                                        onGitInit = viewModel::gitInit,
                                        onGitToggleStage = viewModel::gitToggleStage,
                                        onGitStageAll = viewModel::gitStageAll,
                                        onCommitMessageChange = viewModel::updateCommitMessage,
                                        onGitCommit = viewModel::gitCommit,
                                        onGitCreateBranch = viewModel::gitCreateBranch,
                                        onGitCheckoutBranch = viewModel::gitCheckoutBranch,
                                        onGitMergeBranch = viewModel::gitMergeBranch,
                                        onGitRestoreFile = viewModel::gitRestoreFile,
                                        onGitStash = viewModel::gitStash,
                                        onGitPopStash = viewModel::gitPopStash,
                                        onRunTask = {
                                            viewModel.runTask(it)
                                            viewModel.toggleSidebar()
                                        },
                                        onStartDebug = {
                                            viewModel.startDebugSession(it)
                                            viewModel.toggleSidebar()
                                        },
                                        onRunTests = {
                                            viewModel.runAllTests()
                                            viewModel.toggleSidebar()
                                        },
                                        onSearchExtensions = viewModel::searchExtensions,
                                        onToggleInstallExtension = viewModel::toggleInstallExtension,
                                        onToggleEnableExtension = viewModel::toggleEnableExtension,
                                        onSendAiPrompt = viewModel::sendAiPrompt,
                                        onToggleAiContext = viewModel::toggleAiIncludeContext,
                                        onRunLocalHelper = viewModel::runLocalAiHelper,
                                        pythonDependencies = pythonDependencies,
                                        lspServers = lspServers,
                                        pythonAvailable = pythonAvailable,
                                        onCreateNotebook = viewModel::createNotebook,
                                        onCreateSampleDataset = { viewModel.createSampleDataset() },
                                        onConvertActivePyToNotebook = viewModel::convertActivePyToNotebook,
                                        onOpenColabUrl = viewModel::openExternalBrowserUrl,
                                        onImportGitHubNotebook = viewModel::importGitHubNotebook,
                                        onSelectTask = viewModel::selectTask,
                                        onCancelTask = viewModel::cancelActiveTask,
                                        onReloadTasks = viewModel::reloadTasksConfig,
                                        onCancelTests = viewModel::cancelTests,
                                        modifier = Modifier.width(sidebarWidth),
                                    )
                                    VerticalDivider(thickness = 1.dp, color = c.border)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .background(c.editorBg.copy(alpha = 0.55f))
                                            .clickable { viewModel.toggleSidebar() }
                                    )
                                }
                            }
                        }
                    }

                    // Mobile Extra Developer Key Row
                    HorizontalDivider(thickness = 0.5.dp, color = c.border)
                    ExtraKeyRow(
                        ctrlActive = state.ctrlActive,
                        altActive = state.altActive,
                        shiftActive = state.shiftActive,
                        onToggleCtrl = viewModel::toggleCtrl,
                        onToggleAlt = viewModel::toggleAlt,
                        onToggleShift = viewModel::toggleShift,
                        onEscape = {
                            viewModel.setFindVisible(false)
                            viewModel.setShowCommandPalette(false)
                            viewModel.setShowQuickOpen(false)
                        },
                        onInsert = { text -> viewModel.insertSnippetAtEnd(text) },
                    )

                    // Bottom Status Bar
                    StatusBar(
                        branchName = state.gitState.currentBranch,
                        errorCount = state.errorCount,
                        warningCount = state.warningCount,
                        cursorLine = state.activeTab?.cursorLine ?: 1,
                        cursorCol = state.activeTab?.cursorCol ?: 1,
                        languageLabel = state.activeTab?.language?.label ?: "Plain Text",
                        tabSize = state.settings.tabSize,
                        useCrlf = state.useCrlf,
                        themeName = palette.displayName,
                        onBranchClick = { viewModel.selectActivityTab(ActivityTab.SOURCE_CONTROL) },
                        onProblemsClick = { viewModel.toggleBottomPanel(BottomTab.PROBLEMS) },
                        onCursorClick = { viewModel.setShowGoToLine(true) },
                        onToggleEol = viewModel::toggleLineEndings,
                        onThemeClick = { viewModel.setShowSettings(true) },
                        modifier = Modifier.navigationBarsPadding(),
                    )
                }
            }
        }

        if (state.showCommandPalette || state.showQuickOpen) {
            CommandPaletteDialog(
                isQuickOpen = state.showQuickOpen,
                commands = viewModel.allCommands,
                workspaceFiles = remember(state.fileTree) { viewModel.listAllWorkspaceFiles() },
                onExecuteCommand = viewModel::executeCommand,
                onOpenFile = { viewModel.openFile(it) },
                onDismiss = {
                    viewModel.setShowCommandPalette(false)
                    viewModel.setShowQuickOpen(false)
                },
            )
        }

        if (state.showSettings) {
            SettingsDialog(
                settings = state.settings,
                onUpdateSettings = viewModel::updateSettings,
                onImportSafFolder = onRequestSafFolder,
                onDismiss = { viewModel.setShowSettings(false) },
            )
        }

        if (state.showGoToLine) {
            val maxLine = state.activeTab?.content?.count { it == '\n' }?.plus(1) ?: 1
            GoToLineDialog(
                maxLine = maxLine,
                onJump = viewModel::jumpToLine,
                onDismiss = { viewModel.setShowGoToLine(false) },
            )
        }

        if (state.showDevTools) {
            DevToolsDialog(
                activeTab = state.activeToolTab,
                onSelectTab = viewModel::setActiveToolTab,
                toolchainReport = toolchainReport,
                lspServers = lspServers,
                onInsertSnippet = { snippet -> viewModel.insertSnippetAtEnd(snippet.body) },
                onExportZip = {
                    val safeName = state.settings.activeWorkspaceName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    onRequestExportZip("$safeName-backup.zip")
                },
                onRefreshRuntimes = viewModel::refreshToolchains,
                onDismiss = { viewModel.setShowDevTools(false) },
            )
        }

        if (state.showWorkstationCenter) {
            WorkstationCenterDialog(
                toolchainReport = toolchainReport,
                execPolicyProbe = execPolicyProbe,
                lspServers = lspServers,
                gitBackend = gitBackend,
                terminalSessionCount = state.terminalSessions.size,
                persistentPythonAlive = viewModel.isLocalPythonKernelAlive,
                jupyterState = jupyterState,
                extensionInstalledCount = state.extensions.count { it.installed },
                workspaceSizeBytes = workspaceSizeBytes,
                onRefreshHealth = viewModel::refreshToolchains,
                onInitRealGit = viewModel::initRealGitRepository,
                onRestartLocalPython = viewModel::restartLocalPythonKernel,
                onConnectJupyter = viewModel::connectJupyterServer,
                onDisconnectJupyter = viewModel::disconnectJupyterServer,
                onInterruptJupyter = viewModel::interruptJupyterKernel,
                onRestartJupyter = viewModel::restartJupyterKernel,
                onOpenColab = { viewModel.openExternalBrowserUrl(com.example.data.ColabIntegration.COLAB_HOME_URL) },
                onExportZip = {
                    val safeName = state.settings.activeWorkspaceName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    onRequestExportZip("$safeName-backup.zip")
                },
                onDismiss = { viewModel.setShowWorkstationCenter(false) },
            )
        }
    }
}
