package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.JupyterNotebook
import com.example.data.NotebookCell
import com.example.data.NotebookCellType
import com.example.data.NotebookEngine
import com.example.data.NotebookOutputItem
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun NotebookWorkbench(
    notebookJson: String,
    kernelAvailable: Boolean,
    onNotebookJsonChange: (String) -> Unit,
    onRunCell: (NotebookCell) -> Unit,
    onRunAllCells: () -> Unit,
    onExportPython: () -> Unit,
    onOpenColab: () -> Unit,
    onToggleRawJson: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    val parsedResult = remember(notebookJson) { NotebookEngine.parse(notebookJson) }
    val previewMarkdown = remember { mutableStateMapOf<String, Boolean>() }

    if (parsedResult.isFailure) {
        Column(
            modifier = modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Invalid .ipynb JSON structure",
                color = c.error,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = parsedResult.exceptionOrNull()?.message ?: "Could not parse notebook.",
                color = c.textSecondary,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily,
            )
            Text(
                text = "Switch to Raw JSON to repair",
                color = c.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.accentSoft)
                    .clickable(onClick = onToggleRawJson)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        return
    }

    val nb = parsedResult.getOrThrow()

    fun updateNotebook(next: JupyterNotebook) {
        onNotebookJsonChange(NotebookEngine.serialize(next))
    }

    Column(modifier = modifier.fillMaxSize().background(c.editorBg)) {
        // Notebook Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.panelBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Honest kernel badge
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (kernelAvailable) c.success.copy(alpha = 0.16f) else c.warning.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (kernelAvailable) "Local: Python 3" else "Local Editor • Colab Cloud",
                    color = if (kernelAvailable) c.success else c.warning,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            NotebookChip("+ Code", "nb_add_code") {
                updateNotebook(NotebookEngine.addCell(nb, NotebookCellType.CODE))
            }
            NotebookChip("+ MD", "nb_add_md") {
                updateNotebook(NotebookEngine.addCell(nb, NotebookCellType.MARKDOWN, "### Note\n"))
            }
            NotebookChip("+ Raw", "nb_add_raw") {
                updateNotebook(NotebookEngine.addCell(nb, NotebookCellType.RAW))
            }
            NotebookChip("Run All", "nb_run_all", icon = Icons.Outlined.PlayArrow, accent = true) {
                onRunAllCells()
            }
            NotebookChip("Clear Out", "nb_clear_out", icon = Icons.Outlined.ClearAll) {
                updateNotebook(NotebookEngine.clearOutputs(nb))
            }
            NotebookChip("Export .py", "nb_export_py", icon = Icons.Outlined.Code) {
                onExportPython()
            }
            NotebookChip("Open Colab", "nb_open_colab", icon = Icons.Outlined.OpenInBrowser, accent = true) {
                onOpenColab()
            }
            NotebookChip("Raw JSON", "nb_raw_json") {
                onToggleRawJson()
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = c.border)

        Text(
            text = "nbformat ${nb.nbformat}.${nb.nbformatMinor}  •  ${nb.cells.size} cell(s)  •  Kernel metadata: ${nb.kernelDisplayName}",
            color = c.textMuted,
            fontSize = 10.5.sp,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(nb.cells, key = { _, cell -> cell.id }) { idx, cell ->
                val isMdPreview = previewMarkdown[cell.id] == true && cell.type == NotebookCellType.MARKDOWN
                NotebookCellCard(
                    cell = cell,
                    index = idx,
                    total = nb.cells.size,
                    markdownPreview = isMdPreview,
                    onTogglePreview = { previewMarkdown[cell.id] = !isMdPreview },
                    onSourceChange = { src -> updateNotebook(NotebookEngine.updateCellSource(nb, cell.id, src)) },
                    onRun = { onRunCell(cell) },
                    onCycleType = {
                        val next = when (cell.type) {
                            NotebookCellType.CODE -> NotebookCellType.MARKDOWN
                            NotebookCellType.MARKDOWN -> NotebookCellType.RAW
                            NotebookCellType.RAW -> NotebookCellType.CODE
                        }
                        updateNotebook(NotebookEngine.changeCellType(nb, cell.id, next))
                    },
                    onMoveUp = { updateNotebook(NotebookEngine.moveCell(nb, cell.id, -1)) },
                    onMoveDown = { updateNotebook(NotebookEngine.moveCell(nb, cell.id, 1)) },
                    onDuplicate = { updateNotebook(NotebookEngine.duplicateCell(nb, cell.id)) },
                    onDelete = { updateNotebook(NotebookEngine.deleteCell(nb, cell.id)) },
                )
            }
            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun NotebookChip(
    label: String,
    tag: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalIdeColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (accent) c.accentSoft else c.editorBg)
            .border(0.5.dp, if (accent) c.accent.copy(alpha = 0.5f) else c.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (accent) c.accent else c.textSecondary, modifier = Modifier.size(14.dp))
        }
        Text(
            text = label,
            color = if (accent) c.accent else c.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun NotebookCellCard(
    cell: NotebookCell,
    index: Int,
    total: Int,
    markdownPreview: Boolean,
    onTogglePreview: () -> Unit,
    onSourceChange: (String) -> Unit,
    onRun: () -> Unit,
    onCycleType: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = LocalIdeColors.current
    val badgeColor = when (cell.type) {
        NotebookCellType.CODE -> c.accent
        NotebookCellType.MARKDOWN -> c.success
        NotebookCellType.RAW -> c.textMuted
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.sidebarBg)
            .border(1.dp, c.border, RoundedCornerShape(10.dp)),
    ) {
        // Cell header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.panelBg)
                .padding(start = 8.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (cell.type == NotebookCellType.CODE) "[${cell.executionCount ?: " "}]" else "#${index + 1}",
                color = c.textMuted,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = cell.type.badge,
                color = badgeColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor.copy(alpha = 0.14f))
                    .clickable(onClick = onCycleType)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
            Spacer(modifier = Modifier.weight(1f))

            if (cell.type == NotebookCellType.CODE) {
                IconButton(onClick = onRun, modifier = Modifier.testTag("nb_run_cell_$index")) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Run cell", tint = c.success, modifier = Modifier.size(18.dp))
                }
            }
            if (cell.type == NotebookCellType.MARKDOWN) {
                IconButton(onClick = onTogglePreview) {
                    Icon(Icons.Outlined.Visibility, contentDescription = "Toggle Markdown preview", tint = if (markdownPreview) c.accent else c.textMuted, modifier = Modifier.size(16.dp))
                }
            }
            IconButton(onClick = onMoveUp, enabled = index > 0) {
                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move cell up", tint = if (index > 0) c.textSecondary else c.textMuted.copy(alpha = 0.3f), modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onMoveDown, enabled = index < total - 1) {
                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move cell down", tint = if (index < total - 1) c.textSecondary else c.textMuted.copy(alpha = 0.3f), modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onDuplicate) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate cell", tint = c.textSecondary, modifier = Modifier.size(15.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete cell", tint = c.textMuted, modifier = Modifier.size(16.dp))
            }
        }

        // Cell body
        if (markdownPreview) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                cell.source.split('\n').forEach { line ->
                    val trimmed = line.trimStart()
                    when {
                        trimmed.startsWith("# ") -> Text(trimmed.removePrefix("# "), color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        trimmed.startsWith("## ") -> Text(trimmed.removePrefix("## "), color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        trimmed.startsWith("### ") -> Text(trimmed.removePrefix("### "), color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        else -> Text(line, color = c.textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.editorBg)
                    .padding(10.dp),
            ) {
                if (cell.source.isEmpty()) {
                    Text(
                        text = if (cell.type == NotebookCellType.CODE) "# Write Python code…" else "Write ${cell.type.jsonName}…",
                        color = c.textMuted,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                }
                BasicTextField(
                    value = cell.source,
                    onValueChange = onSourceChange,
                    textStyle = TextStyle(
                        color = c.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    ),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp),
                )
            }
        }

        // Safe outputs renderer
        if (cell.outputs.isNotEmpty()) {
            HorizontalDivider(thickness = 0.5.dp, color = c.border)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.editorBg.copy(alpha = 0.7f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                cell.outputs.forEach { out ->
                    NotebookOutputView(out)
                }
            }
        }
    }
}

@Composable
private fun NotebookOutputView(out: NotebookOutputItem) {
    val c = LocalIdeColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (out.text.isNotBlank()) {
            Text(
                text = out.text.trimEnd(),
                color = if (out.outputType == "error" || out.streamName == "stderr") c.error else c.textPrimary,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontFamily = JetBrainsMonoFontFamily,
            )
        }
        val base64Img = out.imagePngBase64 ?: out.imageJpegBase64
        if (base64Img != null && base64Img.length < 4_000_000) {
            val bitmap = remember(base64Img) {
                runCatching {
                    val bytes = Base64.decode(base64Img.trim(), Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Notebook image output",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }
        }
        if (out.htmlPresent || out.svgPresent) {
            Text(
                text = "[Rich HTML/SVG output preserved losslessly in .ipynb — raw active markup is isolated for security]",
                color = c.warning,
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
            )
        }
    }
}
