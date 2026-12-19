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
import com.example.model.BottomTab
import com.example.model.DebugState
import com.example.model.Diagnostic
import com.example.model.DiagnosticSeverity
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
                IconButton(onClick = onRunTests, modifier = Modifier.testTag("tests_run_button")) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Run tests", tint = c.success, modifier = Modifier.size(18.dp))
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
            BottomTab.OUTPUT -> OutputTabView(lines = outputLines, modifier = Modifier.weight(1f))
            BottomTab.DEBUG_CONSOLE -> DebugConsoleTabView(
                state = debugState,
                onStep = onStepDebug,
                onStop = onStopDebug,
                modifier = Modifier.weight(1f),
            )
            BottomTab.TESTS -> TestsTabView(
                results = testResults,
                onRunAll = onRunTests,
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
private fun OutputTabView(lines: List<String>, modifier: Modifier = Modifier) {
    val c = LocalIdeColors.current
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No output logs yet.", color = c.textMuted, fontSize = 12.sp)
        }
        return
    }
    LazyColumn(modifier = modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        items(lines) { line ->
            Text(line, color = c.textSecondary, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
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
        if (state.isRunning) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("DEBUG: ${state.configName} (line ${state.currentLine})", color = c.warning, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onStep) {
                    Icon(Icons.Outlined.SkipNext, contentDescription = "Step next line", tint = c.accent, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onStop) {
                    Icon(Icons.Outlined.Stop, contentDescription = "Stop debug session", tint = c.error, modifier = Modifier.size(18.dp))
                }
            }
        }
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(state.traceLines.ifEmpty { listOf("Open Run & Debug sidebar to start a static step-trace session.") }) { line ->
                Text(line, color = c.textSecondary, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }
    }
}

@Composable
private fun TestsTabView(
    results: List<TestResultItem>,
    onRunAll: () -> Unit,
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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Discover & Run Workspace Tests", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }
    LazyColumn(modifier = modifier.fillMaxSize().padding(vertical = 4.dp)) {
        items(results) { item ->
            val icon = if (item.status == TestStatus.PASSED) Icons.Outlined.CheckCircleOutline else Icons.Outlined.ErrorOutline
            val tint = if (item.status == TestStatus.PASSED) c.success else c.error
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = item.status.name, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Text("${item.file} — ${item.detail} (${item.durationMs}ms)", color = c.textMuted, fontSize = 11.sp)
                }
            }
        }
    }
}
