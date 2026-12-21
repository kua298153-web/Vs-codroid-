package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ActivityTab
import com.example.model.AiUiState
import com.example.model.ExtensionCompat
import com.example.model.IdeUiState
import com.example.model.LaunchConfig
import com.example.model.TaskConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun SidebarPanel(
    state: IdeUiState,
    aiNotice: String,
    onToggleFolder: (String) -> Unit,
    onOpenFile: (String, Int?) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeletePath: (String) -> Unit,
    onCreateWorkspace: (String, String) -> Unit,
    onSwitchWorkspace: (String) -> Unit,
    onImportSafFolder: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleCaseSensitive: () -> Unit,
    onGitInit: () -> Unit,
    onGitToggleStage: (String, Boolean) -> Unit,
    onGitStageAll: () -> Unit,
    onCommitMessageChange: (String) -> Unit,
    onGitCommit: () -> Unit,
    onGitCreateBranch: (String) -> Unit,
    onGitCheckoutBranch: (String) -> Unit,
    onGitMergeBranch: (String) -> Unit,
    onGitRestoreFile: (String) -> Unit,
    onGitStash: () -> Unit,
    onGitPopStash: () -> Unit,
    onRunTask: (TaskConfig) -> Unit,
    onStartDebug: (LaunchConfig) -> Unit,
    onRunTests: () -> Unit,
    onSearchExtensions: (String) -> Unit,
    onToggleInstallExtension: (String) -> Unit,
    onToggleEnableExtension: (String) -> Unit,
    onSendAiPrompt: (String) -> Unit,
    onToggleAiContext: () -> Unit,
    onRunLocalHelper: (String) -> Unit,
    pythonDependencies: List<com.example.data.PythonDependency>,
    lspServers: List<com.example.data.LspServerDescriptor>,
    pythonAvailable: Boolean,
    onCreateNotebook: (String, Boolean) -> Unit,
    onCreateSampleDataset: () -> Unit,
    onConvertActivePyToNotebook: () -> Unit,
    onOpenColabUrl: (String) -> Unit,
    onImportGitHubNotebook: (String, String, String, String) -> Unit,
    onSelectTask: (String) -> Unit = {},
    onCancelTask: () -> Unit = {},
    onReloadTasks: () -> Unit = {},
    onCancelTests: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(c.sidebarBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.activeActivityTab.label.uppercase(),
                color = c.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = c.border)

        when (state.activeActivityTab) {
            ActivityTab.EXPLORER -> ExplorerSidebar(
                state = state,
                onToggleFolder = onToggleFolder,
                onOpenFile = { onOpenFile(it, null) },
                onCreateFile = onCreateFile,
                onCreateFolder = onCreateFolder,
                onDeletePath = onDeletePath,
                onCreateWorkspace = onCreateWorkspace,
                onSwitchWorkspace = onSwitchWorkspace,
                onImportSafFolder = onImportSafFolder,
            )
            ActivityTab.SEARCH -> SearchSidebar(
                state = state,
                onQueryChange = onSearchQueryChange,
                onToggleCase = onToggleCaseSensitive,
                onOpenHit = { path, line -> onOpenFile(path, line) },
            )
            ActivityTab.SOURCE_CONTROL -> SourceControlSidebar(
                state = state,
                onInit = onGitInit,
                onToggleStage = onGitToggleStage,
                onStageAll = onGitStageAll,
                onCommitMessageChange = onCommitMessageChange,
                onCommit = onGitCommit,
                onCreateBranch = onGitCreateBranch,
                onCheckoutBranch = onGitCheckoutBranch,
                onMergeBranch = onGitMergeBranch,
                onRestoreFile = onGitRestoreFile,
                onStash = onGitStash,
                onPopStash = onGitPopStash,
                onOpenFile = { onOpenFile(it, null) },
            )
            ActivityTab.RUN_DEBUG -> RunDebugSidebar(
                state = state,
                onRunTask = onRunTask,
                onStartDebug = onStartDebug,
                onRunTests = onRunTests,
                onSelectTask = onSelectTask,
                onCancelTask = onCancelTask,
                onReloadTasks = onReloadTasks,
                onCancelTests = onCancelTests,
            )
            ActivityTab.EXTENSIONS -> ExtensionsSidebar(
                state = state,
                onSearch = onSearchExtensions,
                onToggleInstall = onToggleInstallExtension,
                onToggleEnable = onToggleEnableExtension,
            )
            ActivityTab.OUTLINE -> OutlineSidebar(
                state = state,
                onJump = { line ->
                    state.activeTabPath?.let { onOpenFile(it, line) }
                },
            )
            ActivityTab.NOTEBOOKS -> NotebooksColabSidebar(
                pythonAvailable = pythonAvailable,
                pythonDependencies = pythonDependencies,
                lspServers = lspServers,
                onCreateNotebook = onCreateNotebook,
                onCreateSampleDataset = onCreateSampleDataset,
                onConvertActivePyToNotebook = onConvertActivePyToNotebook,
                onOpenColabUrl = onOpenColabUrl,
                onImportGitHubNotebook = onImportGitHubNotebook,
            )
            ActivityTab.AI_CHAT -> AiAssistantSidebar(
                state = state,
                notice = aiNotice,
                onSendPrompt = onSendAiPrompt,
                onToggleContext = onToggleAiContext,
                onRunLocalHelper = onRunLocalHelper,
            )
        }
    }
}

@Composable
private fun ExplorerSidebar(
    state: IdeUiState,
    onToggleFolder: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateFile: (String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeletePath: (String) -> Unit,
    onCreateWorkspace: (String, String) -> Unit,
    onSwitchWorkspace: (String) -> Unit,
    onImportSafFolder: () -> Unit,
) {
    val c = LocalIdeColors.current
    var newEntryMode by remember { mutableStateOf<String?>(null) } // "file" | "folder" | "ws"
    var draftName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Workspace header with actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = state.settings.activeWorkspaceName,
                color = c.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { newEntryMode = "file"; draftName = "" }, modifier = Modifier.testTag("explorer_new_file")) {
                Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = "New file", tint = c.textSecondary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = { newEntryMode = "folder"; draftName = "" }, modifier = Modifier.testTag("explorer_new_folder")) {
                Icon(Icons.Outlined.CreateNewFolder, contentDescription = "New folder", tint = c.textSecondary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onImportSafFolder, modifier = Modifier.testTag("explorer_import_saf")) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = "Import SAF folder", tint = c.accent, modifier = Modifier.size(17.dp))
            }
        }

        if (newEntryMode != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SidebarInput(
                    value = draftName,
                    onValueChange = { draftName = it },
                    placeholder = when (newEntryMode) {
                        "folder" -> "src/utils"
                        "ws" -> "my-project"
                        else -> "src/Helper.kt"
                    },
                    modifier = Modifier.weight(1f),
                    onDone = {
                        if (draftName.isNotBlank()) {
                            when (newEntryMode) {
                                "folder" -> onCreateFolder(draftName.trim())
                                "ws" -> onCreateWorkspace(draftName.trim(), "kotlin")
                                else -> onCreateFile(draftName.trim())
                            }
                        }
                        newEntryMode = null
                    },
                )
                Text(
                    text = "Add",
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            if (draftName.isNotBlank()) {
                                when (newEntryMode) {
                                    "folder" -> onCreateFolder(draftName.trim())
                                    "ws" -> onCreateWorkspace(draftName.trim(), "kotlin")
                                    else -> onCreateFile(draftName.trim())
                                }
                            }
                            newEntryMode = null
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }
        }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            items(state.fileTree, key = { it.relativePath }) { entry ->
                val isOpen = entry.relativePath == state.activeTabPath
                val isExpanded = entry.relativePath in state.expandedFolders
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isOpen) c.accentSoft else c.sidebarBg)
                        .clickable {
                            if (entry.isDirectory) onToggleFolder(entry.relativePath)
                            else onOpenFile(entry.relativePath)
                        }
                        .padding(start = (10 + entry.depth * 14).dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("tree_item_${entry.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (entry.isDirectory) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(15.dp),
                        )
                    } else {
                        Spacer(modifier = Modifier.width(18.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.InsertDriveFile,
                            contentDescription = null,
                            tint = c.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = entry.name,
                        color = if (isOpen) c.accent else c.textPrimary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!entry.isDirectory) {
                        IconButton(onClick = { onDeletePath(entry.relativePath) }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete ${entry.name}",
                                tint = c.textMuted.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        // Workspaces quick switcher
        HorizontalDivider(thickness = 0.5.dp, color = c.border)
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("WORKSPACES", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(
                    text = "+ New",
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { newEntryMode = "ws"; draftName = "" }.padding(4.dp),
                )
            }
            state.workspaces.take(4).forEach { ws ->
                Text(
                    text = if (ws == state.settings.activeWorkspaceName) "● $ws" else "○ $ws",
                    color = if (ws == state.settings.activeWorkspaceName) c.accent else c.textSecondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSwitchWorkspace(ws) }
                        .padding(vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun SearchSidebar(
    state: IdeUiState,
    onQueryChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onOpenHit: (String, Int) -> Unit,
) {
    val c = LocalIdeColors.current
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SidebarInput(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                placeholder = "Search across files…",
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (state.searchCaseSensitive) c.accent else c.editorBg)
                    .border(1.dp, if (state.searchCaseSensitive) c.accent else c.border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleCase)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
            ) {
                Text("Aa", color = if (state.searchCaseSensitive) c.editorBg else c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text("${state.searchResults.size} match(es)", color = c.textMuted, fontSize = 11.sp)
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(state.searchResults) { hit ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onOpenHit(hit.relativePath, hit.line) }
                        .padding(8.dp),
                ) {
                    Text("${hit.relativePath}:${hit.line}", color = c.accent, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
                    Text(hit.preview, color = c.textPrimary, fontSize = 11.5.sp, fontFamily = JetBrainsMonoFontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SourceControlSidebar(
    state: IdeUiState,
    onInit: () -> Unit,
    onToggleStage: (String, Boolean) -> Unit,
    onStageAll: () -> Unit,
    onCommitMessageChange: (String) -> Unit,
    onCommit: () -> Unit,
    onCreateBranch: (String) -> Unit,
    onCheckoutBranch: (String) -> Unit,
    onMergeBranch: (String) -> Unit,
    onRestoreFile: (String) -> Unit,
    onStash: () -> Unit,
    onPopStash: () -> Unit,
    onOpenFile: (String) -> Unit,
) {
    val c = LocalIdeColors.current
    val git = state.gitState
    var newBranchName by remember { mutableStateOf("") }

    if (!git.initialized) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("No local snapshot Git repository found.", color = c.textSecondary, fontSize = 12.5.sp)
            Button(
                onClick = onInit,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Initialize Repository")
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text("LOCAL SNAPSHOT GIT • ${git.currentBranch}", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SidebarInput(
                    value = newBranchName,
                    onValueChange = { newBranchName = it },
                    placeholder = "new-branch",
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Create",
                    color = c.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        if (newBranchName.isNotBlank()) {
                            onCreateBranch(newBranchName)
                            newBranchName = ""
                        }
                    }.padding(6.dp),
                )
            }
            if (git.branches.size > 1) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    git.branches.forEach { b ->
                        val isCurrent = b == git.currentBranch
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isCurrent) c.accent else c.editorBg)
                                .border(0.5.dp, if (isCurrent) c.accent else c.border, RoundedCornerShape(4.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = b,
                                color = if (isCurrent) c.editorBg else c.textSecondary,
                                fontSize = 10.sp,
                                modifier = Modifier.clickable { onCheckoutBranch(b) },
                            )
                            if (!isCurrent) {
                                Text(
                                    text = "Merge",
                                    color = c.accent,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { onMergeBranch(b) }
                                        .padding(start = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SidebarInput(
                value = state.commitMessage,
                onValueChange = onCommitMessageChange,
                placeholder = "Commit message…",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onCommit,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Commit", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onStageAll) {
                    Text("Stage All", fontSize = 11.sp, color = c.textPrimary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                OutlinedButton(onClick = onStash, modifier = Modifier.weight(1f)) {
                    Text("Stash", fontSize = 11.sp, color = c.textPrimary)
                }
                OutlinedButton(onClick = onPopStash, modifier = Modifier.weight(1f)) {
                    Text("Pop (${git.stashes.size})", fontSize = 11.sp, color = c.textPrimary)
                }
            }
        }

        item {
            Text("CHANGES (${git.changes.size})", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        items(git.changes) { ch ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFile(ch.relativePath) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = ch.status.badge,
                    color = if (ch.staged) c.success else c.warning,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = ch.relativePath,
                    color = c.textPrimary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (ch.status == com.example.model.GitChangeStatus.MODIFIED) {
                    IconButton(onClick = { onRestoreFile(ch.relativePath) }) {
                        Icon(
                            imageVector = Icons.Outlined.Restore,
                            contentDescription = "Restore ${ch.relativePath} from HEAD",
                            tint = c.textMuted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                IconButton(onClick = { onToggleStage(ch.relativePath, ch.staged) }) {
                    Icon(
                        imageVector = if (ch.staged) Icons.Outlined.Remove else Icons.Outlined.Add,
                        contentDescription = if (ch.staged) "Unstage" else "Stage",
                        tint = if (ch.staged) c.warning else c.success,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("HISTORY (${git.commits.size})", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        items(git.commits.take(15)) { cm ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.editorBg)
                    .padding(8.dp),
            ) {
                Text("${cm.hash}  ${cm.message}", color = c.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Text("${cm.branch} • ${cm.fileCount} file(s)", color = c.textMuted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun RunDebugSidebar(
    state: IdeUiState,
    onRunTask: (TaskConfig) -> Unit,
    onStartDebug: (LaunchConfig) -> Unit,
    onRunTests: () -> Unit,
    onSelectTask: (String) -> Unit,
    onCancelTask: () -> Unit,
    onReloadTasks: () -> Unit,
    onCancelTests: () -> Unit,
) {
    val c = LocalIdeColors.current
    val activeRun = state.activeTaskRun
    val isTaskRunning = activeRun?.status == com.example.model.TaskRunStatus.RUNNING
    val selectedTask = state.tasks.firstOrNull { it.label == state.selectedTaskLabel } ?: state.tasks.firstOrNull()

    LazyColumn(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("LAUNCH CONFIGS (launch.json)", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(
                    text = if (state.debugState.isDapSupported) "DAP Ready" else "No DAP",
                    color = if (state.debugState.isDapSupported) c.success else c.warning,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background((if (state.debugState.isDapSupported) c.success else c.warning).copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        items(state.launchConfigs) { cfg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.editorBg)
                    .border(1.dp, c.border, RoundedCornerShape(8.dp))
                    .clickable { onStartDebug(cfg) }
                    .padding(10.dp)
                    .testTag("launch_config_${cfg.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = "Launch ${cfg.name}", tint = c.success, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(cfg.name, color = c.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    Text("${cfg.type} • ${cfg.program}", color = c.textMuted, fontSize = 10.5.sp, fontFamily = JetBrainsMonoFontFamily)
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("TASKS (tasks.json)", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(
                    text = "Reload",
                    color = c.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onReloadTasks)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("tasks_reload_button"),
                )
            }
        }

        if (!state.taskLoadError.isNullOrBlank()) {
            item {
                Text(
                    text = state.taskLoadError,
                    color = c.error,
                    fontSize = 10.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.error.copy(alpha = 0.12f))
                        .border(1.dp, c.error.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(8.dp)
                        .testTag("tasks_error_banner"),
                )
            }
        }

        items(state.tasks) { task ->
            val isSelected = task.label == selectedTask?.label
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) c.accentSoft else c.editorBg)
                    .border(1.dp, if (isSelected) c.accent else c.border, RoundedCornerShape(8.dp))
                    .clickable { onSelectTask(task.label) }
                    .padding(10.dp)
                    .testTag("task_item_${task.label}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(task.label, color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = task.group ?: task.type,
                            color = c.accent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(c.accent.copy(alpha = 0.12f))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                    if (task.description.isNotBlank()) {
                        Text(task.description, color = c.textMuted, fontSize = 10.5.sp)
                    }
                    if (task.dependsOn.isNotEmpty()) {
                        Text(
                            text = "dependsOn: ${task.dependsOn.joinToString(", ")}",
                            color = c.textMuted,
                            fontSize = 10.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                        )
                    }
                }
                IconButton(onClick = { onRunTask(task) }) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Run ${task.label}", tint = c.accent, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (selectedTask != null) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isTaskRunning) {
                        OutlinedButton(
                            onClick = onCancelTask,
                            modifier = Modifier.weight(1f).testTag("sidebar_cancel_task"),
                        ) {
                            Text("Stop '${activeRun.taskLabel}'", color = c.error, fontSize = 11.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onRunTask(selectedTask) },
                            modifier = Modifier.weight(1f).testTag("sidebar_run_selected_task"),
                        ) {
                            Text("Run Selected", color = c.accent, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("TEST RUNNERS", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            if (state.availableTestRunners.isEmpty()) {
                Text(
                    "No executable test runner detected (Gradle+JDK, python3, or node). Tests will report NOT RUN or UNSUPPORTED.",
                    color = c.warning,
                    fontSize = 10.5.sp,
                )
            } else {
                Text(
                    "Detected: ${state.availableTestRunners.joinToString(", ")}",
                    color = c.success,
                    fontSize = 10.5.sp,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (state.testsRunning) {
                OutlinedButton(onClick = onCancelTests, modifier = Modifier.fillMaxWidth().testTag("sidebar_cancel_tests")) {
                    Text("Cancel Test Run", color = c.error, fontSize = 12.sp)
                }
            } else {
                OutlinedButton(onClick = onRunTests, modifier = Modifier.fillMaxWidth().testTag("sidebar_run_tests")) {
                    Text("Run Workspace Tests", color = c.textPrimary, fontSize = 12.sp)
                }
            }
        }

        if (state.taskHistory.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text("RECENT TASK RUNS", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            items(state.taskHistory.take(5)) { rec ->
                val tint = when (rec.status) {
                    com.example.model.TaskRunStatus.SUCCEEDED -> c.success
                    com.example.model.TaskRunStatus.FAILED, com.example.model.TaskRunStatus.TIMED_OUT -> c.error
                    com.example.model.TaskRunStatus.RUNNING, com.example.model.TaskRunStatus.PENDING -> c.accent
                    else -> c.warning
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.editorBg)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(rec.taskLabel, color = c.textPrimary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text(
                        text = buildString {
                            append(rec.status.label)
                            if (rec.exitCode != null) append(" (${rec.exitCode})")
                            append(" • ${rec.durationMs}ms")
                        },
                        color = tint,
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                }
            }
        }

        if (state.debugState.mode == com.example.model.DebugMode.ACTIVE && state.debugState.isRunning) {
            item {
                Text("CALL STACK", color = c.success, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                state.debugState.callStack.forEach { frame ->
                    Text(
                        "${frame.functionName} (${frame.file}:${frame.line})",
                        color = c.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionsSidebar(
    state: IdeUiState,
    onSearch: (String) -> Unit,
    onToggleInstall: (String) -> Unit,
    onToggleEnable: (String) -> Unit,
) {
    val c = LocalIdeColors.current
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SidebarInput(
                value = state.extensionQuery,
                onValueChange = onSearch,
                placeholder = "Search Open VSX…",
                modifier = Modifier.weight(1f),
                onDone = { onSearch(state.extensionQuery) },
            )
            IconButton(onClick = { onSearch(state.extensionQuery) }) {
                Icon(Icons.Outlined.Search, contentDescription = "Search Open VSX", tint = c.accent, modifier = Modifier.size(18.dp))
            }
        }
        Text(state.extensionSourceNote, color = c.textMuted, fontSize = 10.5.sp)
        if (state.extensionLoading) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = c.accent)
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.extensions, key = { it.id }) { ext ->
                val badgeColor = when (ext.compatibility) {
                    ExtensionCompat.WORKS_NATIVE -> c.success
                    ExtensionCompat.ANDROID_ADAPTATION -> c.warning
                    ExtensionCompat.NODE_REQUIRED -> c.info
                    ExtensionCompat.NATIVE_UNSUPPORTED, ExtensionCompat.RESTRICTED -> c.error
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.editorBg)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ext.name, color = c.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("v${ext.version}", color = c.textMuted, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
                    }
                    Text(ext.description, color = c.textSecondary, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(ext.compatibility.label, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    if (ext.note.isNotBlank()) {
                        Text(ext.note, color = c.textMuted, fontSize = 10.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        if (ext.compatibility != ExtensionCompat.RESTRICTED) {
                            Text(
                                text = if (ext.installed) "Uninstall" else "Install",
                                color = if (ext.installed) c.warning else c.editorBg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (ext.installed) c.panelBg else c.accent)
                                    .clickable { onToggleInstall(ext.id) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                            if (ext.installed) {
                                Text(
                                    text = if (ext.enabled) "Disable" else "Enable",
                                    color = c.textSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .border(1.dp, c.border, RoundedCornerShape(5.dp))
                                        .clickable { onToggleEnable(ext.id) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        } else {
                            Text("Unavailable on Open VSX", color = c.error, fontSize = 10.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlineSidebar(
    state: IdeUiState,
    onJump: (Int) -> Unit,
) {
    val c = LocalIdeColors.current
    if (state.activeSymbols.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text("No symbols extracted for the active file.", color = c.textMuted, fontSize = 12.sp)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(vertical = 6.dp)) {
        items(state.activeSymbols) { sym ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onJump(sym.line) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(c.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(sym.kind.shortLabel, color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(sym.name, color = c.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(":${sym.line}", color = c.textMuted, fontSize = 10.5.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }
    }
}

@Composable
private fun NotebooksColabSidebar(
    pythonAvailable: Boolean,
    pythonDependencies: List<com.example.data.PythonDependency>,
    lspServers: List<com.example.data.LspServerDescriptor>,
    onCreateNotebook: (String, Boolean) -> Unit,
    onCreateSampleDataset: () -> Unit,
    onConvertActivePyToNotebook: () -> Unit,
    onOpenColabUrl: (String) -> Unit,
    onImportGitHubNotebook: (String, String, String, String) -> Unit,
) {
    val c = LocalIdeColors.current
    var nbName by remember { mutableStateOf("analysis") }
    var ghOwner by remember { mutableStateOf("googlecolab") }
    var ghRepo by remember { mutableStateOf("colabtools") }
    var ghBranch by remember { mutableStateOf("main") }
    var ghPath by remember { mutableStateOf("notebooks/sample.ipynb") }

    val colabRef = remember(ghOwner, ghRepo, ghBranch, ghPath) {
        com.example.data.ColabGitHubRef(ghOwner, ghRepo, ghBranch, ghPath)
    }
    val builtUrlResult = remember(colabRef) { com.example.data.ColabIntegration.buildColabGitHubUrl(colabRef) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (pythonAvailable) c.success.copy(alpha = 0.14f) else c.warning.copy(alpha = 0.14f))
                    .border(1.dp, if (pythonAvailable) c.success.copy(alpha = 0.45f) else c.warning.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(8.dp),
            ) {
                Text(
                    text = if (pythonAvailable) {
                        "Local python3 binary detected. Native editing + local code cell execution available."
                    } else {
                        "No local python3 binary detected. Native .ipynb editing works offline; execute on Google Colab in external browser."
                    },
                    color = c.textPrimary,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                )
            }
        }

        item {
            Text("LOCAL NOTEBOOKS & DATASETS", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            SidebarInput(value = nbName, onValueChange = { nbName = it }, placeholder = "notebook_name", modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { onCreateNotebook(nbName, false) },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
                    modifier = Modifier.weight(1f).testTag("nb_create_blank"),
                ) { Text("New .ipynb", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { onCreateNotebook(nbName, true) },
                    modifier = Modifier.weight(1f).testTag("nb_create_ml"),
                ) { Text("ML Starter", fontSize = 11.sp, color = c.textPrimary) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                OutlinedButton(onClick = onCreateSampleDataset, modifier = Modifier.weight(1f)) {
                    Text("Sample CSV", fontSize = 11.sp, color = c.textPrimary)
                }
                OutlinedButton(onClick = onConvertActivePyToNotebook, modifier = Modifier.weight(1f)) {
                    Text(".py → .ipynb", fontSize = 11.sp, color = c.textPrimary)
                }
            }
        }

        item {
            HorizontalDivider(thickness = 0.5.dp, color = c.border)
            Spacer(modifier = Modifier.height(6.dp))
            Text("GOOGLE COLAB WORKFLOW (BROWSER)", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { onOpenColabUrl(com.example.data.ColabIntegration.COLAB_HOME_URL) },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
                    modifier = Modifier.weight(1f).testTag("colab_open_home"),
                ) { Text("Open Colab", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = { onOpenColabUrl(com.example.data.ColabIntegration.COLAB_NEW_NOTEBOOK_URL) },
                    modifier = Modifier.weight(1f),
                ) { Text("New Cloud", fontSize = 11.sp, color = c.textPrimary) }
            }
        }

        item {
            Text("GITHUB → COLAB / IMPORT", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SidebarInput(value = ghOwner, onValueChange = { ghOwner = it }, placeholder = "owner", modifier = Modifier.weight(1f))
                SidebarInput(value = ghRepo, onValueChange = { ghRepo = it }, placeholder = "repo", modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SidebarInput(value = ghBranch, onValueChange = { ghBranch = it }, placeholder = "branch", modifier = Modifier.weight(0.6f))
                SidebarInput(value = ghPath, onValueChange = { ghPath = it }, placeholder = "path/nb.ipynb", modifier = Modifier.weight(1.4f))
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = builtUrlResult.getOrElse { "Invalid ref: ${it.message}" },
                color = if (builtUrlResult.isSuccess) c.accent else c.error,
                fontSize = 9.5.sp,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { builtUrlResult.onSuccess { onOpenColabUrl(it) } },
                    enabled = builtUrlResult.isSuccess,
                    modifier = Modifier.weight(1f),
                ) { Text("Launch Colab", fontSize = 10.5.sp, color = c.textPrimary) }
                OutlinedButton(
                    onClick = { onImportGitHubNotebook(ghOwner, ghRepo, ghBranch, ghPath) },
                    enabled = builtUrlResult.isSuccess,
                    modifier = Modifier.weight(1f),
                ) { Text("Fetch .ipynb", fontSize = 10.5.sp, color = c.textPrimary) }
            }
        }

        item {
            HorizontalDivider(thickness = 0.5.dp, color = c.border)
            Spacer(modifier = Modifier.height(4.dp))
            Text("PYTHON DEPS (${pythonDependencies.size})", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        if (pythonDependencies.isEmpty()) {
            item {
                Text("No requirements.txt or pyproject.toml found in workspace.", color = c.textMuted, fontSize = 10.5.sp)
            }
        } else {
            items(pythonDependencies.take(15)) { dep ->
                Text("${dep.name}${dep.constraint}  (${dep.sourceFile})", color = c.textSecondary, fontSize = 10.5.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }

        item {
            HorizontalDivider(thickness = 0.5.dp, color = c.border)
            Spacer(modifier = Modifier.height(4.dp))
            Text("CAPABILITY MATRIX", color = c.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        items(com.example.data.ColabIntegration.capabilityMatrix) { cap ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.editorBg)
                    .padding(7.dp),
            ) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(cap.name, color = c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Text(cap.mode, color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
                }
                Text(cap.detail, color = c.textMuted, fontSize = 9.5.sp)
            }
        }

        item {
            val installedCount = lspServers.count { it.installed }
            Text(
                text = "LSP probe: $installedCount/${lspServers.size} server binaries installed (heuristic intelligence active for missing servers).",
                color = c.textMuted,
                fontSize = 9.5.sp,
            )
        }
    }
}

@Composable
private fun AiAssistantSidebar(
    state: IdeUiState,
    notice: String,
    onSendPrompt: (String) -> Unit,
    onToggleContext: () -> Unit,
    onRunLocalHelper: (String) -> Unit,
) {
    val c = LocalIdeColors.current
    var prompt by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Explicit in-app notice required when Firebase setup was declined
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(c.warning.copy(alpha = 0.14f))
                .border(1.dp, c.warning.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                .padding(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = c.warning, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(notice, color = c.textPrimary, fontSize = 10.5.sp, lineHeight = 14.sp)
        }

        // Explicit project-context consent toggle (OFF by default)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(c.editorBg)
                .border(0.5.dp, c.border, RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleContext)
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .testTag("ai_context_consent_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Share active file context",
                color = c.textSecondary,
                fontSize = 10.5.sp,
            )
            Text(
                text = if (state.aiIncludeContext) "ON" else "OFF",
                color = if (state.aiIncludeContext) c.success else c.textMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
            )
        }

        // Honest deterministic offline code-assist tools (zero cloud AI)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "explain" to "Explain",
                "review" to "Review",
                "test" to "Draft Tests",
                "diff" to "Diff Summary",
            ).forEach { (kind, label) ->
                Text(
                    text = label,
                    color = c.accent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.accentSoft)
                        .clickable { onRunLocalHelper(kind) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("local_helper_$kind"),
                )
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.aiMessages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isUser) c.accentSoft else c.editorBg)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!isUser) Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.dp))
                        Text(
                            text = if (isUser) "You" else if (msg.isPlaceholder) "Assistant (Sample)" else "Assistant",
                            color = if (isUser) c.accent else c.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(msg.content, color = c.textPrimary, fontSize = 11.5.sp, lineHeight = 16.sp)
                }
            }
            if (state.aiState is AiUiState.Generating) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = c.accent)
                        Text("Generating sample response…", color = c.textMuted, fontSize = 11.sp)
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SidebarInput(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = "Ask about active file…",
                modifier = Modifier.weight(1f),
                onDone = {
                    if (prompt.isNotBlank()) {
                        onSendPrompt(prompt)
                        prompt = ""
                    }
                },
            )
            IconButton(
                onClick = {
                    if (prompt.isNotBlank()) {
                        onSendPrompt(prompt)
                        prompt = ""
                    }
                },
                modifier = Modifier.testTag("ai_send_button"),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send prompt", tint = c.accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SidebarInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onDone: (() -> Unit)? = null,
) {
    val c = LocalIdeColors.current
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(c.editorBg)
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = c.textMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = c.textPrimary, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily),
            cursorBrush = SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
