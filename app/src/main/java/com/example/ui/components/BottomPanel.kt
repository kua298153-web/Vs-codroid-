package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import com.example.model.BottomTab
import com.example.model.DebugMode
import com.example.model.DebugState
import com.example.model.Diagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.TaskRunRecord
import com.example.model.TaskRunStatus
import com.example.model.TerminalLineKind
import com.example.model.TerminalSession
import com.example.model.TestResultItem
import com.example.model.TestStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun BottomPanel(
    activeTab: BottomTab,
    terminalSessions: List<TerminalSession>,
    activeTerminal: TerminalSession?,
    terminalRunning: Boolean,
    diagnostics: List<Diagnostic>,
    outputLines: List<String>,
    debugState: DebugState,
    testResults: List<TestResultItem>,
    onSelectTab: (BottomTab) -> Unit,
    onClosePanel: () -> Unit,
    onRunCommand: (String) -> Unit,
    onCancelCommand: () -> Unit,
    onNewTerminal: () -> Unit,
    onSelectTerminal: (String) -> Unit,
    onCloseTerminal: (String) -> Unit,
    onSelectDiagnostic: (Diagnostic) -> Unit,
    onQuickFix: (Diagnostic) -> Unit,
    onStepDebug: () -> Unit,
    onStopDebug: () -> Unit,
    onRunTests: () -> Unit,
    activeTaskRun: TaskRunRecord? = null,
    testsRunning: Boolean = false,
    onCancelTask: () -> Unit = {},
    onClearOutput: () -> Unit = {},
    onCancelTests: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.panelBg),
    ) {
        HorizontalDivider(thickness = 1.dp, color = c.border)
        // Panel tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    val badge = when (tab) {
                        BottomTab.PROBLEMS -> if (diagnostics.isNotEmpty()) " (${diagnostics.size})" else ""
                        BottomTab.TESTS -> if (testResults.isNotEmpty()) " (${testResults.size})" else ""
                        else -> ""
                    }
                    Box(
                        modifier = Modifier
                            .clickable { onSelectTab(tab) }
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .testTag("bottom_tab_${tab.name.lowercase()}"),
                    ) {
                        Text(
                            text = "${tab.label.uppercase()}$badge",
                            color = if (selected) c.accent else c.textMuted,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
            if (activeTab == BottomTab.TERMINAL) {
                IconButton(onClick = onNewTerminal, modifier = Modifier.testTag("terminal_new_tab")) {
                    Icon(Icons.Outlined.Add, contentDescription = "New terminal session", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            if (activeTab == BottomTab.TESTS) {
                if (testsRunning) {
                    IconButton(onClick = onCancelTests, modifier = Modifier.testTag("tests_cancel_button")) {
                        Icon(Icons.Outlined.Stop, contentDescription = "Cancel tests", tint = c.error, modifier = Modifier.size(18.dp))
                    }
                } else {
                    IconButton(onClick = onRunTests, modifier = Modifier.testTag("tests_run_button")) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = "Run tests", tint = c.success, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (activeTab == BottomTab.OUTPUT) {
                if (activeTaskRun?.status == TaskRunStatus.RUNNING) {
                    IconButton(onClick = onCancelTask, modifier = Modifier.testTag("output_cancel_task_button")) {
                        Icon(Icons.Outlined.Stop, contentDescription = "Stop running task", tint = c.error, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = onClearOutput, modifier = Modifier.testTag("output_clear_button")) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear output", tint = c.textMuted, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onClosePanel, modifier = Modifier.testTag("bottom_panel_close")) {
                Icon(Icons.Outlined.Close, contentDescription = "Close bottom panel", tint = c.textMuted, modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = c.border)

        when (activeTab) {
            BottomTab.TERMINAL -> TerminalTabView(
                sessions = terminalSessions,
                active = activeTerminal,
                isRunning = terminalRunning,
                onSelect = onSelectTerminal,
                onClose = onCloseTerminal,
                onRunCommand = onRunCommand,
                onCancelCommand = onCancelCommand,
                modifier = Modifier.weight(1f),
            )
            BottomTab.PROBLEMS -> ProblemsTabView(
                diagnostics = diagnostics,
                onSelect = onSelectDiagnostic,
                onQuickFix = onQuickFix,
                modifier = Modifier.weight(1f),
            )
            BottomTab.OUTPUT -> OutputTabView(
                lines = outputLines,
                activeTaskRun = activeTaskRun,
                onCancelTask = onCancelTask,
                modifier = Modifier.weight(1f),
            )
            BottomTab.DEBUG_CONSOLE -> DebugConsoleTabView(
                state = debugState,
                onStep = onStepDebug,
                onStop = onStopDebug,
                modifier = Modifier.weight(1f),
            )
            BottomTab.TESTS -> TestsTabView(
                results = testResults,
                testsRunning = testsRunning,
                onRunAll = onRunTests,
                onCancel = onCancelTests,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TerminalTabView(
    sessions: List<TerminalSession>,
    active: TerminalSession?,
    isRunning: Boolean,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onRunCommand: (String) -> Unit,
    onCancelCommand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    var commandText by remember { mutableStateOf("") }
    var historyIndex by remember(active?.id, active?.history?.size) { mutableStateOf(-1) }
    val listState = rememberLazyListState()

    LaunchedEffect(active?.lines?.size) {
        val count = active?.lines?.size ?: 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (sessions.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.activityBarBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                sessions.forEach { s ->
                    val isSelected = s.id == active?.id
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isSelected) c.editorBg else c.activityBarBg)
                            .clickable { onSelect(s.id) }
                            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(s.title, color = if (isSelected) c.accent else c.textMuted, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close ${s.title}",
                            tint = c.textMuted,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(13.dp)
                                .clickable { onClose(s.id) },
                        )
                    }
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(active?.lines.orEmpty()) { line ->
                val color = when (line.kind) {
                    TerminalLineKind.INPUT -> c.accent
                    TerminalLineKind.ERROR -> c.error
                    TerminalLineKind.SYSTEM -> c.textMuted
                    TerminalLineKind.OUTPUT -> c.textPrimary
                }
                Text(
                    text = line.text,
                    color = color,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    lineHeight = 16.sp,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.editorBg)
                .border(0.5.dp, c.border)
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (active?.cwdRelative.isNullOrBlank()) "$ " else "${active?.cwdRelative} $ ",
                color = c.success,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
            )
            Box(modifier = Modifier.weight(1f)) {
                if (commandText.isEmpty()) {
                    Text(
                        text = "Enter shell command (try: help, ls, git status)",
                        color = c.textMuted,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                }
                BasicTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = c.textPrimary,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    ),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (commandText.isNotBlank()) {
                            onRunCommand(commandText)
                            commandText = ""
                        }
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .testTag("terminal_command_input"),
                )
            }
            val history = active?.history.orEmpty()
            if (history.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val nextIdx = if (historyIndex == -1) history.lastIndex else (historyIndex - 1).coerceAtLeast(0)
                        historyIndex = nextIdx
                        commandText = history.getOrNull(nextIdx).orEmpty()
                    },
                    modifier = Modifier.testTag("terminal_history_up"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowUp,
                        contentDescription = "Previous command",
                        tint = c.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = {
                        if (historyIndex != -1) {
                            val nextIdx = historyIndex + 1
                            if (nextIdx >= history.size) {
                                historyIndex = -1
                                commandText = ""
                            } else {
                                historyIndex = nextIdx
                                commandText = history[nextIdx]
                            }
                        }
                    },
                    modifier = Modifier.testTag("terminal_history_down"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Next command",
                        tint = c.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (isRunning) {
                IconButton(
                    onClick = onCancelCommand,
                    modifier = Modifier.testTag("terminal_cancel_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = "Cancel running command",
                        tint = c.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = {
                        if (commandText.isNotBlank()) {
                            onRunCommand(commandText)
                            commandText = ""
                            historyIndex = -1
                        }
                    },
                    modifier = Modifier.testTag("terminal_send_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = "Run command",
                        tint = c.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProblemsTabView(
    diagnostics: List<Diagnostic>,
    onSelect: (Diagnostic) -> Unit,
    onQuickFix: (Diagnostic) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    if (diagnostics.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No problems detected in workspace.", color = c.textMuted, fontSize = 12.sp)
        }
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(vertical = 4.dp),
    ) {
        items(diagnostics) { d ->
            val icon = when (d.severity) {
                DiagnosticSeverity.ERROR -> Icons.Outlined.ErrorOutline
                DiagnosticSeverity.WARNING -> Icons.Outlined.WarningAmber
                DiagnosticSeverity.INFO -> Icons.Outlined.Info
            }
            val tint = when (d.severity) {
                DiagnosticSeverity.ERROR -> c.error
                DiagnosticSeverity.WARNING -> c.warning
                DiagnosticSeverity.INFO -> c.info
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(d) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = d.severity.name, tint = tint, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(d.message, color = c.textPrimary, fontSize = 12.sp)
                    Text(
                        "${d.relativePath}:${d.line}:${d.col}  [${d.code}]",
                        color = c.textMuted,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                }
                if (d.quickFixLabel != null) {
                    Text(
                        text = "Fix",
                        color = c.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, c.accent.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .clickable { onQuickFix(d) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OutputTabView(
    lines: List<String>,
    activeTaskRun: TaskRunRecord?,
    onCancelTask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Column(modifier = modifier.fillMaxSize()) {
        if (activeTaskRun != null) {
            val statusColor = when (activeTaskRun.status) {
                TaskRunStatus.SUCCEEDED -> c.success
                TaskRunStatus.RUNNING, TaskRunStatus.PENDING -> c.accent
                TaskRunStatus.FAILED, TaskRunStatus.TIMED_OUT -> c.error
                TaskRunStatus.CANCELLED, TaskRunStatus.UNSUPPORTED -> c.warning
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.activityBarBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = activeTaskRun.status.label.uppercase(),
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(statusColor.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    text = buildString {
                        append(activeTaskRun.taskLabel)
                        if (activeTaskRun.exitCode != null) append(" • exit ${activeTaskRun.exitCode}")
                        if (activeTaskRun.status != TaskRunStatus.RUNNING) append(" • ${activeTaskRun.durationMs}ms")
                    },
                    color = c.textPrimary,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    modifier = Modifier.weight(1f),
                )
                if (activeTaskRun.status == TaskRunStatus.RUNNING) {
                    Text(
                        text = "Stop",
                        color = c.error,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .border(1.dp, c.error.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                            .clickable(onClick = onCancelTask)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("output_stop_inline"),
                    )
                }
            }
        }
        if (lines.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No output logs yet.", color = c.textMuted, fontSize = 12.sp)
            }
        } else {
            val listState = rememberLazyListState()
            LaunchedEffect(lines.size) {
                if (lines.isNotEmpty()) listState.animateScrollToItem(lines.lastIndex)
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(lines) { line ->
                    val tint = when {
                        line.startsWith("[err]") || line.contains("FAILED") || line.contains("ERROR") -> c.error
                        line.startsWith("[task]") || line.startsWith("[test]") || line.startsWith("[dap]") -> c.accent
                        else -> c.textSecondary
                    }
                    Text(line, color = tint, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
                }
            }
        }
    }
}

@Composable
private fun DebugConsoleTabView(
    state: DebugState,
    onStep: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Column(modifier = modifier.fillMaxSize().padding(10.dp)) {
        if (state.mode == DebugMode.UNSUPPORTED) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.warning.copy(alpha = 0.14f))
                    .border(1.dp, c.warning.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = "DAP unsupported", tint = c.warning, modifier = Modifier.size(16.dp))
                Text(
                    text = state.statusMessage.ifBlank { "No compatible DAP adapter installed. Real debugging is unsupported on this device." },
                    color = c.warning,
                    fontSize = 11.sp,
                )
            }
        } else if (state.mode == DebugMode.ACTIVE && state.isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "DAP: ${state.configName} (${state.adapterName}) — line ${state.currentLine}",
                    color = c.success,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onStep, modifier = Modifier.testTag("debug_step_button")) {
                    Icon(Icons.Outlined.SkipNext, contentDescription = "Step next line", tint = c.accent, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onStop, modifier = Modifier.testTag("debug_stop_button")) {
                    Icon(Icons.Outlined.Stop, contentDescription = "Stop debug session", tint = c.error, modifier = Modifier.size(18.dp))
                }
            }
        } else if (state.mode == DebugMode.CONNECTING || state.mode == DebugMode.ERROR) {
            val tint = if (state.mode == DebugMode.ERROR) c.error else c.accent
            Text(
                text = "${state.mode.label}: ${state.statusMessage}",
                color = tint,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(state.traceLines.ifEmpty { listOf("Open Run & Debug sidebar to launch a DAP adapter session when available.") }) { line ->
                val tint = when {
                    line.contains("UNSUPPORTED") -> c.warning
                    line.contains("ERROR") -> c.error
                    else -> c.textSecondary
                }
                Text(line, color = tint, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }
    }
}

@Composable
private fun TestsTabView(
    results: List<TestResultItem>,
    testsRunning: Boolean,
    onRunAll: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    if (results.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.accentSoft)
                    .clickable(onClick = onRunAll)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("tests_empty_run_button"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Run Workspace Tests", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }
    Column(modifier = modifier.fillMaxSize()) {
        if (testsRunning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.activityBarBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Executing real test runner…", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                    text = "Cancel",
                    color = c.error,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .border(1.dp, c.error.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                        .clickable(onClick = onCancel)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp)) {
            items(results) { item ->
                val (icon, tint) = when (item.status) {
                    TestStatus.PASSED -> Icons.Outlined.CheckCircleOutline to c.success
                    TestStatus.FAILED -> Icons.Outlined.ErrorOutline to c.error
                    TestStatus.RUNNING, TestStatus.PENDING -> Icons.Outlined.HourglassEmpty to c.accent
                    TestStatus.NOT_RUN -> Icons.Outlined.Info to c.textMuted
                    TestStatus.UNSUPPORTED, TestStatus.CANCELLED -> Icons.Outlined.WarningAmber to c.warning
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = item.status.label, tint = tint, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.name, color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = item.status.label.uppercase(),
                                color = tint,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        val meta = buildString {
                            append(item.file)
                            if (item.runner.isNotBlank()) append(" [${item.runner}]")
                            if (item.exitCode != null) append(" exit=${item.exitCode}")
                            if (item.durationMs > 0L) append(" (${item.durationMs}ms)")
                        }
                        Text(meta, color = c.textMuted, fontSize = 10.5.sp, fontFamily = JetBrainsMonoFontFamily)
                        if (item.detail.isNotBlank()) {
                            Text(item.detail, color = c.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
