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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.IdeSettings
import com.example.ui.theme.AllIdeThemes
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun SettingsDialog(
    settings: IdeSettings,
    onUpdateSettings: ((IdeSettings) -> IdeSettings) -> Unit,
    onImportSafFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalIdeColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.sidebarBg)
                .border(1.dp, c.border, RoundedCornerShape(14.dp)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Settings & Themes", color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("settings_close")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close settings", tint = c.textSecondary)
                }
            }
            HorizontalDivider(thickness = 1.dp, color = c.border)

            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("COLOR THEME", color = c.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AllIdeThemes.forEach { theme ->
                        val selected = theme.id == settings.themeId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) c.accentSoft else c.editorBg)
                                .border(1.dp, if (selected) c.accent else c.border, RoundedCornerShape(8.dp))
                                .clickable { onUpdateSettings { it.copy(themeId = theme.id) } }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(theme.editorBg)
                                    .border(2.dp, theme.accent, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(theme.displayName, color = c.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            if (selected) {
                                Text("ACTIVE", color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = c.border)
                Text("EDITOR", color = c.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                Column {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Font Size", color = c.textPrimary, fontSize = 13.sp)
                        Text("${settings.fontSizeSp} sp", color = c.accent, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
                    }
                    Slider(
                        value = settings.fontSizeSp.toFloat(),
                        onValueChange = { v -> onUpdateSettings { it.copy(fontSizeSp = v.toInt()) } },
                        valueRange = 10f..20f,
                        steps = 9,
                    )
                }

                SettingSwitch("Word Wrap", settings.wordWrap) { onUpdateSettings { s -> s.copy(wordWrap = it) } }
                SettingSwitch("Show Line Numbers", settings.showLineNumbers) { onUpdateSettings { s -> s.copy(showLineNumbers = it) } }
                SettingSwitch("Show Minimap Strip", settings.showMinimap) { onUpdateSettings { s -> s.copy(showMinimap = it) } }
                SettingSwitch("Auto Save Changes", settings.autoSave) { onUpdateSettings { s -> s.copy(autoSave = it) } }
                SettingSwitch("Allow JS in HTML Preview", settings.allowPreviewJs) { onUpdateSettings { s -> s.copy(allowPreviewJs = it) } }

                HorizontalDivider(thickness = 0.5.dp, color = c.border)
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onImportSafFolder()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Folder via Android SAF", color = c.textPrimary, fontSize = 13.sp)
                }

                Text("KEYBOARD SHORTCUTS", color = c.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Ctrl+P Quick Open • Ctrl+Shift+P Palette • Ctrl+S Save • Ctrl+F Find • Ctrl+B Sidebar • Ctrl+J Panel • Ctrl+Z/Y Undo/Redo",
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    lineHeight = 16.sp,
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = LocalIdeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = c.textPrimary, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
