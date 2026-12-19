package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

private data class ExtraKeySpec(
    val label: String,
    val insertText: String? = null,
    val id: String,
)

private val developerKeys = listOf(
    ExtraKeySpec("ESC", id = "esc"),
    ExtraKeySpec("TAB", "\t", id = "tab"),
    ExtraKeySpec("CTRL", id = "ctrl"),
    ExtraKeySpec("ALT", id = "alt"),
    ExtraKeySpec("SHFT", id = "shift"),
    ExtraKeySpec("{", "{", id = "lbrace"),
    ExtraKeySpec("}", "}", id = "rbrace"),
    ExtraKeySpec("(", "(", id = "lparen"),
    ExtraKeySpec(")", ")", id = "rparen"),
    ExtraKeySpec("[", "[", id = "lbrack"),
    ExtraKeySpec("]", "]", id = "rbrack"),
    ExtraKeySpec(";", ";", id = "semi"),
    ExtraKeySpec(":", ":", id = "colon"),
    ExtraKeySpec("=", "=", id = "eq"),
    ExtraKeySpec("->", " -> ", id = "arrow"),
    ExtraKeySpec("/", "/", id = "slash"),
    ExtraKeySpec("\"", "\"", id = "dquote"),
    ExtraKeySpec("'", "'", id = "squote"),
    ExtraKeySpec("|", "|", id = "pipe"),
    ExtraKeySpec("&", "&", id = "amp"),
    ExtraKeySpec("_", "_", id = "under"),
    ExtraKeySpec("$", "$", id = "dollar"),
)

@Composable
fun ExtraKeyRow(
    ctrlActive: Boolean,
    altActive: Boolean,
    shiftActive: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onToggleShift: () -> Unit,
    onEscape: () -> Unit,
    onInsert: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(c.panelBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        developerKeys.forEach { key ->
            val isActive = (key.id == "ctrl" && ctrlActive) ||
                (key.id == "alt" && altActive) ||
                (key.id == "shift" && shiftActive)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .widthIn(min = 40.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isActive) c.accent else c.sidebarBg)
                    .border(1.dp, if (isActive) c.accent else c.border, RoundedCornerShape(6.dp))
                    .clickable {
                        when (key.id) {
                            "ctrl" -> onToggleCtrl()
                            "alt" -> onToggleAlt()
                            "shift" -> onToggleShift()
                            "esc" -> onEscape()
                            else -> key.insertText?.let(onInsert)
                        }
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("extra_key_${key.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = key.label,
                    color = if (isActive) c.editorBg else c.textPrimary,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                )
            }
        }
    }
}
