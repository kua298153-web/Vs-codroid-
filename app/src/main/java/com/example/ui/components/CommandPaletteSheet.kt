package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.IdeCommand
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun CommandPaletteDialog(
    isQuickOpen: Boolean,
    commands: List<IdeCommand>,
    workspaceFiles: List<String>,
    onExecuteCommand: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalIdeColors.current
    var query by remember { mutableStateOf(if (isQuickOpen) "" else ">") }
    val showCommands = query.startsWith(">")
    val searchTerm = query.removePrefix(">").trim().lowercase()

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.sidebarBg)
                .border(1.dp, c.border, RoundedCornerShape(12.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.editorBg)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                if (query.isEmpty()) {
                    Text("Type file name, or '>' for commands…", color = c.textMuted, fontSize = 13.sp)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = c.textPrimary,
                        fontSize = 13.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    ),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().testTag("palette_input"),
                )
            }
            HorizontalDivider(thickness = 1.dp, color = c.border)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                if (showCommands) {
                    val filtered = commands.filter {
                        searchTerm.isEmpty() ||
                            it.title.lowercase().contains(searchTerm) ||
                            it.category.lowercase().contains(searchTerm)
                    }
                    items(filtered) { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onExecuteCommand(cmd.id) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cmd.title, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(cmd.category, color = c.textMuted, fontSize = 11.sp)
                            }
                            if (cmd.shortcut.isNotEmpty()) {
                                Text(
                                    text = cmd.shortcut,
                                    color = c.accent,
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                )
                            }
                        }
                    }
                } else {
                    val filteredFiles = workspaceFiles.filter {
                        searchTerm.isEmpty() || it.lowercase().contains(searchTerm)
                    }
                    items(filteredFiles) { path ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenFile(path)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                        ) {
                            Text(path.substringAfterLast('/'), color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(path, color = c.textMuted, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
                        }
                    }
                }
            }
        }
    }
}
