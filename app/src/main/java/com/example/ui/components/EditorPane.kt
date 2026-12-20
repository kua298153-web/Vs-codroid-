package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Difference
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LanguageIntelligence
import com.example.data.SyntaxHighlighter
import com.example.model.DiffLine
import com.example.model.IdeSettings
import com.example.model.LanguageId
import com.example.model.OpenTab
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun EditorPane(
    openTabs: List<OpenTab>,
    activeTab: OpenTab?,
    settings: IdeSettings,
    findVisible: Boolean,
    findQuery: String,
    replaceQuery: String,
    workspaceName: String,
    recentWorkspaces: List<String>,
    diffProvider: (OpenTab) -> List<DiffLine>,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onContentChange: (String, String, Int, Int) -> Unit,
    onToggleBreakpoint: (String, Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    onFormat: () -> Unit,
    onToggleFind: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onReplaceAll: () -> Unit,
    onToggleDiff: () -> Unit,
    onTogglePreview: () -> Unit,
    onCreateNewFile: () -> Unit,
    onOpenQuickOpen: () -> Unit,
    onOpenSafFolder: () -> Unit,
    onOpenTerminal: () -> Unit,
    onSwitchWorkspace: (String) -> Unit,
    pendingInsert: Pair<Long, String>? = null,
    onConsumeInsert: () -> Unit = {},
    pendingJumpLine: Pair<Long, Int>? = null,
    onConsumeJumpLine: () -> Unit = {},
    notebookRawMode: Boolean = false,
    datasetRawMode: Boolean = false,
    pythonKernelAvailable: Boolean = false,
    onToggleNotebookRaw: () -> Unit = {},
    onToggleDatasetRaw: () -> Unit = {},
    onRunNotebookCell: (com.example.data.NotebookCell) -> Unit = {},
    onRunAllNotebookCells: () -> Unit = {},
    onExportNotebookToPy: () -> Unit = {},
    onOpenColab: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.editorBg),
    ) {
        if (openTabs.isEmpty() || activeTab == null) {
            WelcomeScreen(
                workspaceName = workspaceName,
                recentWorkspaces = recentWorkspaces,
                onNewFile = onCreateNewFile,
                onQuickOpen = onOpenQuickOpen,
                onOpenSafFolder = onOpenSafFolder,
                onOpenTerminal = onOpenTerminal,
                onSwitchWorkspace = onSwitchWorkspace,
            )
            return@Column
        }

        // Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(c.tabBarBg)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            openTabs.forEach { tab ->
                val isActive = tab.relativePath == activeTab.relativePath
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .background(if (isActive) c.tabActiveBg else c.tabBarBg)
                        .border(
                            width = 0.5.dp,
                            color = c.border,
                        )
                        .clickable { onSelectTab(tab.relativePath) }
                        .padding(start = 12.dp, end = 2.dp)
                        .testTag("editor_tab_${tab.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(c.accent, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = tab.name,
                        color = if (isActive) c.textPrimary else c.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                    )
                    if (tab.isDirty) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(c.warning, CircleShape)
                        )
                    }
                    IconButton(
                        onClick = { onCloseTab(tab.relativePath) },
                        modifier = Modifier.testTag("close_tab_${tab.name}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close ${tab.name}",
                            tint = c.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        // Breadcrumbs + Editor Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(c.editorBg)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = activeTab.relativePath.replace("/", "  ›  "),
                color = c.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onUndo, enabled = activeTab.undoStack.isNotEmpty()) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                    contentDescription = "Undo",
                    tint = if (activeTab.undoStack.isNotEmpty()) c.textSecondary else c.textMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onRedo, enabled = activeTab.redoStack.isNotEmpty()) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Redo,
                    contentDescription = "Redo",
                    tint = if (activeTab.redoStack.isNotEmpty()) c.textSecondary else c.textMuted.copy(alpha = 0.4f),
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onToggleFind) {
                Icon(
                    imageVector = Icons.Outlined.FindReplace,
                    contentDescription = "Find and replace",
                    tint = if (findVisible) c.accent else c.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onFormat) {
                Icon(
                    imageVector = Icons.Outlined.AutoFixHigh,
                    contentDescription = "Format document",
                    tint = c.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onToggleDiff) {
                Icon(
                    imageVector = Icons.Outlined.Difference,
                    contentDescription = "Toggle diff vs HEAD",
                    tint = if (activeTab.showDiff) c.accent else c.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
            if (activeTab.language == LanguageId.HTML || activeTab.language == LanguageId.MARKDOWN) {
                IconButton(
                    onClick = onTogglePreview,
                    modifier = Modifier.testTag("editor_preview_toggle"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Visibility,
                        contentDescription = "Toggle preview",
                        tint = if (activeTab.showPreview) c.accent else c.textSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            IconButton(onClick = onSave) {
                Icon(
                    imageVector = Icons.Outlined.Save,
                    contentDescription = "Save file",
                    tint = if (activeTab.isDirty) c.warning else c.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = c.border)

        // Find / Replace bar
        AnimatedVisibility(visible = findVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.panelBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MiniInput(
                    value = findQuery,
                    onValueChange = onFindQueryChange,
                    placeholder = "Find",
                    modifier = Modifier.weight(1f),
                )
                MiniInput(
                    value = replaceQuery,
                    onValueChange = onReplaceQueryChange,
                    placeholder = "Replace",
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.accent)
                        .clickable(onClick = onReplaceAll)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(text = "All", color = c.editorBg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Body: Diff / Preview / Live Syntax-Highlighted Code Editor
        when {
            activeTab.showDiff -> {
                val diffLines = remember(activeTab.relativePath, activeTab.content) {
                    diffProvider(activeTab)
                }
                DiffView(diffLines = diffLines, modifier = Modifier.weight(1f))
            }
            activeTab.showPreview && (activeTab.language == LanguageId.HTML || activeTab.language == LanguageId.MARKDOWN) -> {
                PreviewPane(
                    content = activeTab.content,
                    language = activeTab.language,
                    allowJs = settings.allowPreviewJs,
                    isDark = c.isDark,
                    modifier = Modifier.weight(1f),
                )
            }
            activeTab.language == LanguageId.IPYNB && !notebookRawMode -> {
                NotebookWorkbench(
                    notebookJson = activeTab.content,
                    kernelAvailable = pythonKernelAvailable,
                    onNotebookJsonChange = { json -> onContentChange(activeTab.relativePath, json, 1, 1) },
                    onRunCell = onRunNotebookCell,
                    onRunAllCells = onRunAllNotebookCells,
                    onExportPython = onExportNotebookToPy,
                    onOpenColab = onOpenColab,
                    onToggleRawJson = onToggleNotebookRaw,
                    modifier = Modifier.weight(1f),
                )
            }
            (activeTab.language == LanguageId.CSV || activeTab.language == LanguageId.TSV || activeTab.language == LanguageId.JSONL) && !datasetRawMode -> {
                DatasetViewer(
                    fileName = activeTab.name,
                    content = activeTab.content,
                    onToggleRaw = onToggleDatasetRaw,
                    modifier = Modifier.weight(1f),
                )
            }
            else -> {
                CodeEditorSurface(
                    tab = activeTab,
                    settings = settings,
                    pendingInsert = pendingInsert,
                    onConsumeInsert = onConsumeInsert,
                    pendingJumpLine = pendingJumpLine,
                    onConsumeJumpLine = onConsumeJumpLine,
                    onContentChange = onContentChange,
                    onToggleBreakpoint = onToggleBreakpoint,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CodeEditorSurface(
    tab: OpenTab,
    settings: IdeSettings,
    pendingInsert: Pair<Long, String>?,
    onConsumeInsert: () -> Unit,
    pendingJumpLine: Pair<Long, Int>?,
    onConsumeJumpLine: () -> Unit,
    onContentChange: (String, String, Int, Int) -> Unit,
    onToggleBreakpoint: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val lineHeightSp = (settings.fontSizeSp * 1.48f).sp

    var tfv by remember(tab.relativePath) {
        val initialIdx = LanguageIntelligence.lineToIndex(tab.content, tab.cursorLine)
        mutableStateOf(TextFieldValue(tab.content, TextRange(initialIdx)))
    }

    // Sync external edits (Undo, Redo, Format, Replace All, Git Restore/Merge)
    LaunchedEffect(tab.relativePath, tab.content) {
        if (tfv.text != tab.content) {
            val safeCursor = tfv.selection.end.coerceIn(0, tab.content.length)
            tfv = TextFieldValue(tab.content, TextRange(safeCursor))
        }
    }

    // Cursor-aware insert from ExtraKeyRow or Snippets
    LaunchedEffect(pendingInsert) {
        val payload = pendingInsert ?: return@LaunchedEffect
        val snippet = payload.second
        val start = tfv.selection.min.coerceIn(0, tfv.text.length)
        val end = tfv.selection.max.coerceIn(0, tfv.text.length)
        val nextText = tfv.text.substring(0, start) + snippet + tfv.text.substring(end)
        val nextCursor = start + snippet.length
        tfv = TextFieldValue(nextText, TextRange(nextCursor))
        val (line, col) = LanguageIntelligence.indexToLineCol(nextText, nextCursor)
        onContentChange(tab.relativePath, nextText, line, col)
        onConsumeInsert()
    }

    // Jump to line from GoToLineDialog, Outline, Search, or Problems
    LaunchedEffect(pendingJumpLine) {
        val target = pendingJumpLine ?: return@LaunchedEffect
        val idx = LanguageIntelligence.lineToIndex(tfv.text, target.second)
        tfv = tfv.copy(selection = TextRange(idx))
        onConsumeJumpLine()
    }

    val lines = remember(tfv.text) { tfv.text.split('\n') }
    val suggestions = remember(tfv.text, tfv.selection.end, tab.language) {
        LanguageIntelligence.suggestCompletions(tfv.text, tfv.selection.end, tab.language)
    }

    val highlightTransformation = remember(tab.language, c.syntax) {
        VisualTransformation { raw ->
            TransformedText(
                SyntaxHighlighter.highlight(raw.text, tab.language, c.syntax),
                OffsetMapping.Identity,
            )
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(vScroll),
        ) {
            // Line numbers & breakpoint gutter
            if (settings.showLineNumbers) {
                Column(
                    modifier = Modifier
                        .background(c.editorBg)
                        .padding(top = 10.dp, bottom = 32.dp, start = 4.dp, end = 8.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    lines.forEachIndexed { idx, _ ->
                        val lineNo = idx + 1
                        val hasBp = lineNo in tab.breakpoints
                        Row(
                            modifier = Modifier
                                .clickable { onToggleBreakpoint(tab.relativePath, lineNo) }
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(if (hasBp) c.error else Color.Transparent, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = lineNo.toString(),
                                color = if (lineNo == tab.cursorLine) c.lineNumberActive else c.lineNumber,
                                fontSize = (settings.fontSizeSp - 1).coerceAtLeast(10).sp,
                                lineHeight = lineHeightSp,
                                fontFamily = JetBrainsMonoFontFamily,
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(c.border.copy(alpha = 0.6f))
                )
            }

            // Editable syntax-highlighted code canvas
            val editorModifier = if (settings.wordWrap) {
                Modifier.weight(1f)
            } else {
                Modifier
                    .weight(1f)
                    .horizontalScroll(hScroll)
            }
            BasicTextField(
                value = tfv,
                onValueChange = { updated ->
                    val smart = LanguageIntelligence.applyAutoCloseOrIndent(
                        oldText = tfv.text,
                        newText = updated.text,
                        oldCursor = tfv.selection.end,
                        newCursor = updated.selection.end,
                        tabSize = settings.tabSize,
                    )
                    val finalValue = if (smart != null) {
                        TextFieldValue(smart.first, TextRange(smart.second))
                    } else updated
                    tfv = finalValue
                    val (line, col) = LanguageIntelligence.indexToLineCol(finalValue.text, finalValue.selection.end)
                    onContentChange(tab.relativePath, finalValue.text, line, col)
                },
                modifier = editorModifier
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .padding(bottom = 80.dp)
                    .testTag("code_editor_input"),
                textStyle = TextStyle(
                    color = c.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = settings.fontSizeSp.sp,
                    lineHeight = lineHeightSp,
                ),
                cursorBrush = SolidColor(c.accent),
                visualTransformation = highlightTransformation,
            )

            // Compact Minimap Strip
            if (settings.showMinimap) {
                Column(
                    modifier = Modifier
                        .width(26.dp)
                        .padding(top = 10.dp, end = 4.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    lines.take(80).forEach { line ->
                        val ratio = (line.trim().length / 48f).coerceIn(0f, 1f)
                        if (ratio > 0.02f) {
                            val barColor = when {
                                line.trimStart().startsWith("//") || line.trimStart().startsWith("#") -> c.syntax.comment.copy(alpha = 0.5f)
                                line.contains("fun ") || line.contains("def ") || line.contains("class ") -> c.accent.copy(alpha = 0.7f)
                                else -> c.textMuted.copy(alpha = 0.35f)
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(2.dp)
                                    .background(barColor, RoundedCornerShape(1.dp))
                            )
                        } else {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            }
        }

        // Inline autocomplete suggestion strip
        if (suggestions.isNotEmpty()) {
            HorizontalDivider(thickness = 0.5.dp, color = c.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.panelBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                suggestions.forEach { s ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.editorBg)
                            .border(0.5.dp, c.border, RoundedCornerShape(6.dp))
                            .clickable {
                                val cursor = tfv.selection.end.coerceIn(0, tfv.text.length)
                                val prefix = LanguageIntelligence.currentWordPrefix(tfv.text, cursor)
                                val replaceStart = (cursor - prefix.length).coerceAtLeast(0)
                                val nextText = tfv.text.substring(0, replaceStart) + s.insertText + tfv.text.substring(cursor)
                                val nextCursor = replaceStart + s.insertText.length
                                tfv = TextFieldValue(nextText, TextRange(nextCursor))
                                val (line, col) = LanguageIntelligence.indexToLineCol(nextText, nextCursor)
                                onContentChange(tab.relativePath, nextText, line, col)
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = s.kind.uppercase(),
                            color = if (s.kind == "snip") c.warning else if (s.kind == "kw") c.accent else c.success,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                        )
                        Text(
                            text = s.label,
                            color = c.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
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
            Text(text = placeholder, color = c.textMuted, fontSize = 12.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = c.textPrimary,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily,
            ),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WelcomeScreen(
    workspaceName: String,
    recentWorkspaces: List<String>,
    onNewFile: () -> Unit,
    onQuickOpen: () -> Unit,
    onOpenSafFolder: () -> Unit,
    onOpenTerminal: () -> Unit,
    onSwitchWorkspace: (String) -> Unit,
) {
    val c = LocalIdeColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Hero Banner with generated artwork
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, c.border, RoundedCornerShape(16.dp)),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.welcome_hero_banner_1797705569097),
                    contentDescription = "VSCodroid geometric IDE artwork",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xE60B0F17),
                                    Color(0x990B0F17),
                                    Color(0x220B0F17),
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Code,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "VSCODROID IDE",
                            color = c.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        )
                    }
                    Text(
                        text = "Code anywhere.\nShip on Android.",
                        color = Color(0xFFF0F6FC),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 27.sp,
                    )
                    Text(
                        text = "Active workspace: $workspaceName",
                        color = Color(0xFFA9B7CC),
                        fontSize = 12.sp,
                    )
                }
            }

            // Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onNewFile,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("welcome_new_file"),
                ) {
                    Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New File", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onQuickOpen,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("welcome_quick_open"),
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open File", fontSize = 13.sp, color = c.textPrimary)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenSafFolder,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("welcome_import_folder"),
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Folder", fontSize = 13.sp, color = c.textPrimary)
                }
                OutlinedButton(
                    onClick = onOpenTerminal,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("welcome_terminal"),
                ) {
                    Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.textPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Terminal", fontSize = 13.sp, color = c.textPrimary)
                }
            }

            // Recent workspaces
            Text(
                text = "RECENT WORKSPACES",
                color = c.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                recentWorkspaces.forEach { ws ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.sidebarBg)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .clickable { onSwitchWorkspace(ws) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = ws,
                            color = c.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
