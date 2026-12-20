package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.ColabIntegration
import com.example.data.DeviceEnvironmentReport
import com.example.data.ExecPolicyProbe
import com.example.data.GitBackendKind
import com.example.data.JupyterConnectionState
import com.example.data.JupyterConnectionStatus
import com.example.data.LspServerDescriptor
import com.example.data.PtyBackendKind
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

/**
 * VSCodroid Workstation Center — Honest operational health dashboard across all 10 subsystems.
 * Displays live probe results, feasibility gate states, remote Jupyter kernel connection controls,
 * and safe repair/maintenance actions. Never displays fake progress percentages or simulated health.
 */
@Composable
fun WorkstationCenterDialog(
    toolchainReport: DeviceEnvironmentReport,
    execPolicyProbe: ExecPolicyProbe?,
    lspServers: List<LspServerDescriptor>,
    gitBackend: GitBackendKind,
    terminalSessionCount: Int,
    persistentPythonAlive: Boolean,
    jupyterState: JupyterConnectionState,
    extensionInstalledCount: Int,
    workspaceSizeBytes: Long,
    onRefreshHealth: () -> Unit,
    onInitRealGit: () -> Unit,
    onRestartLocalPython: () -> Unit,
    onConnectJupyter: (url: String, token: String) -> Unit,
    onDisconnectJupyter: () -> Unit,
    onInterruptJupyter: () -> Unit,
    onRestartJupyter: () -> Unit,
    onOpenColab: () -> Unit,
    onExportZip: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalIdeColors.current
    var jupyterUrl by remember(jupyterState.serverUrl) { mutableStateOf(jupyterState.serverUrl.ifBlank { "https://" }) }
    var jupyterToken by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.panelBg)
                .border(1.dp, c.border, RoundedCornerShape(14.dp)),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.titleBarBg)
                    .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Workstation Center",
                        color = c.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Live Android health & feasibility gates (no simulated status)",
                        color = c.textMuted,
                        fontSize = 11.sp,
                    )
                }
                IconButton(onClick = onRefreshHealth, modifier = Modifier.testTag("wc_refresh_button")) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh health checks", tint = c.accent, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("wc_close_button")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close Workstation Center", tint = c.textSecondary, modifier = Modifier.size(19.dp))
                }
            }
            HorizontalDivider(thickness = 1.dp, color = c.border)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    val execLabel = when {
                        execPolicyProbe == null -> "Pending probe"
                        execPolicyProbe.writableDirExecAllowed -> "Writable dir exec: ALLOWED"
                        else -> "Writable dir exec: BLOCKED (API ${execPolicyProbe.androidApi} W^X)"
                    }
                    val execColor = if (execPolicyProbe?.writableDirExecAllowed == true) c.success else c.warning
                    SubsystemCard(
                        title = "Gate A • Terminal",
                        badge = PtyBackendKind.INTERACTIVE_STREAM.label,
                        badgeColor = c.accent,
                        detail = "$terminalSessionCount session(s) open. Native forkpty() JNI requires NDK/CMake (not installed in this build environment).",
                    )
                }

                item {
                    val installedTools = toolchainReport.tools.count { it.installed }
                    val blocked = execPolicyProbe != null && !execPolicyProbe.writableDirExecAllowed
                    SubsystemCard(
                        title = "Gate B • Runtimes & W^X Policy",
                        badge = if (blocked) "W^X Restricted" else "$installedTools/${toolchainReport.tools.size} binaries",
                        badgeColor = if (blocked) c.warning else c.success,
                        detail = "ABIs: ${toolchainReport.abis} | API ${toolchainReport.androidApi} | Heap: ${toolchainReport.maxHeapMb} MB\n" +
                            (execPolicyProbe?.detail ?: "Tap refresh to probe filesDir execve() policy."),
                    )
                }

                item {
                    SubsystemCard(
                        title = "Git Version Control",
                        badge = if (gitBackend == GitBackendKind.JGIT) "Eclipse JGit (.git)" else "Snapshot Fallback",
                        badgeColor = if (gitBackend == GitBackendKind.JGIT) c.success else c.warning,
                        detail = gitBackend.label + "\nStandard .git repositories support init, status, add, commit, branch, checkout, diff, merge, and HTTPS fetch/pull/push.",
                        actionLabel = if (gitBackend == GitBackendKind.SNAPSHOT_FALLBACK) "Init Real .git" else null,
                        onAction = if (gitBackend == GitBackendKind.SNAPSHOT_FALLBACK) onInitRealGit else null,
                    )
                }

                item {
                    val lspFound = lspServers.count { it.installed }
                    SubsystemCard(
                        title = "LSP Language Intelligence",
                        badge = if (lspFound > 0) "$lspFound server(s) found" else "Heuristic Fallback",
                        badgeColor = if (lspFound > 0) c.success else c.textMuted,
                        detail = "JSON-RPC 2.0 async transport ready (initialize, didOpen/Change/Close, completion, hover, definition, references, publishDiagnostics, cancel). " +
                            if (lspFound == 0) "No native LSP binaries found in PATH." else lspServers.filter { it.installed }.joinToString { it.serverName },
                    )
                }

                item {
                    // Gate C — Persistent & Remote Notebook Kernels
                    val jColor = when (jupyterState.status) {
                        JupyterConnectionStatus.CONNECTED -> c.success
                        JupyterConnectionStatus.CONNECTING -> c.accent
                        JupyterConnectionStatus.ERROR -> c.error
                        JupyterConnectionStatus.DISCONNECTED -> c.textMuted
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.sidebarBg)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Gate C • Notebook Kernels", color = c.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            StatusPill(jupyterState.status.label, jColor)
                        }
                        Text(
                            text = "Local persistent Python 3: ${if (persistentPythonAlive) "RUNNING (shared namespace)" else "Idle / binary dependent"}\n" +
                                "Remote Jupyter Server (REST + WebSocket v5.3):",
                            color = c.textSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                        if (jupyterState.status != JupyterConnectionStatus.CONNECTED) {
                            TextFieldBox("Server URL (https://… or http://localhost:8888)", jupyterUrl) { jupyterUrl = it }
                            TextFieldBox("Auth token (kept in memory only)", jupyterToken, isSecret = true) { jupyterToken = it }
                            if (jupyterState.lastError.isNotBlank()) {
                                Text(jupyterState.lastError, color = c.error, fontSize = 10.5.sp, fontFamily = JetBrainsMonoFontFamily)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ActionChip("Connect Jupyter", "wc_jupyter_connect", accent = true) {
                                    onConnectJupyter(jupyterUrl.trim(), jupyterToken.trim())
                                }
                                ActionChip("Restart Local Py3", "wc_restart_local_py") {
                                    onRestartLocalPython()
                                }
                            }
                        } else {
                            Text(
                                text = "${jupyterState.serverUrl}\nKernel ID: ${jupyterState.kernelId} • State: ${jupyterState.kernelState}",
                                color = c.success,
                                fontSize = 10.5.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ActionChip("Interrupt", "wc_jupyter_interrupt") { onInterruptJupyter() }
                                ActionChip("Restart", "wc_jupyter_restart") { onRestartJupyter() }
                                ActionChip("Disconnect", "wc_jupyter_disconnect") { onDisconnectJupyter() }
                            }
                        }
                    }
                }

                item {
                    SubsystemCard(
                        title = "Google Colab",
                        badge = "External Browser",
                        badgeColor = c.info,
                        detail = "Opens validated GitHub notebooks in Colab via system browser (no embedded WebView OAuth, no fake cloud runtimes). Official Colab MCP/CLI require Python/desktop runtimes.",
                        actionLabel = "Open Colab",
                        onAction = onOpenColab,
                    )
                }

                item {
                    val wsKb = (workspaceSizeBytes / 1024L).coerceAtLeast(1L)
                    SubsystemCard(
                        title = "Storage, Extensions & Tools",
                        badge = "${toolchainReport.freeStorageMb} MB free",
                        badgeColor = if (toolchainReport.freeStorageMb > 200) c.success else c.warning,
                        detail = "Workspace size: ~${wsKb} KB • Installed extensions: $extensionInstalledCount (Open VSX registry) • Debugger: Static step-trace inspector • AI: Placeholder (Firebase declined).",
                        actionLabel = "Export ZIP Backup",
                        onAction = onExportZip,
                    )
                }

                item {
                    val caps = ColabIntegration.capabilityMatrix
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.editorBg)
                            .border(0.5.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Colab & Notebook Capability Matrix", color = c.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        caps.forEach { cap ->
                            Text(
                                text = "• ${cap.name} [${cap.mode}]: ${cap.detail}",
                                color = c.textSecondary,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubsystemCard(
    title: String,
    badge: String,
    badgeColor: Color,
    detail: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = LocalIdeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.sidebarBg)
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = c.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(6.dp))
            StatusPill(badge, badgeColor)
        }
        Text(detail, color = c.textSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(2.dp))
            ActionChip(actionLabel, "wc_action_${title.lowercase().replace(Regex("[^a-z0-9]+"), "_")}", accent = true, onClick = onAction)
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
    ) {
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionChip(label: String, tag: String, accent: Boolean = false, onClick: () -> Unit) {
    val c = LocalIdeColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) c.accentSoft else c.editorBg)
            .border(0.5.dp, if (accent) c.accent.copy(alpha = 0.6f) else c.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
    ) {
        Text(label, color = if (accent) c.accent else c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TextFieldBox(
    placeholder: String,
    value: String,
    isSecret: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    val c = LocalIdeColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(c.editorBg)
            .border(0.5.dp, c.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = c.textMuted, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (isSecret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            textStyle = TextStyle(color = c.textPrimary, fontSize = 11.5.sp, fontFamily = JetBrainsMonoFontFamily),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
