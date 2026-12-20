package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIdeColors

@Composable
fun TopCommandBar(
    workspaceName: String,
    activeFileName: String?,
    onToggleSidebar: () -> Unit,
    onOpenQuickOpen: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onToggleSplit: () -> Unit,
    onToggleTerminal: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onOpenDevTools: () -> Unit,
    onOpenWorkstationCenter: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(c.titleBarBg)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onToggleSidebar,
            modifier = Modifier.testTag("top_toggle_sidebar"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Menu,
                contentDescription = "Toggle sidebar",
                tint = c.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }

        // Unified Quick Open / Command Palette pill
        Row(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.editorBg)
                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenQuickOpen)
                .padding(horizontal = 10.dp)
                .testTag("top_quick_open_bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = c.textMuted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (activeFileName != null) "$workspaceName — $activeFileName" else workspaceName,
                color = c.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(
            onClick = onRunDiagnostics,
            modifier = Modifier.testTag("top_run_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = "Run diagnostics",
                tint = c.success,
                modifier = Modifier.size(20.dp),
            )
        }

        IconButton(
            onClick = onToggleSplit,
            modifier = Modifier.testTag("top_split_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.VerticalSplit,
                contentDescription = "Split editor",
                tint = c.textSecondary,
                modifier = Modifier.size(19.dp),
            )
        }

        IconButton(
            onClick = onToggleTerminal,
            modifier = Modifier.testTag("top_terminal_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Terminal,
                contentDescription = "Toggle terminal",
                tint = c.textSecondary,
                modifier = Modifier.size(19.dp),
            )
        }

        IconButton(
            onClick = onOpenDevTools,
            modifier = Modifier.testTag("top_devtools_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Build,
                contentDescription = "Open developer tools",
                tint = c.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }

        IconButton(
            onClick = onOpenWorkstationCenter,
            modifier = Modifier.testTag("top_workstation_center_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.HealthAndSafety,
                contentDescription = "Open Workstation Center",
                tint = c.accent,
                modifier = Modifier.size(19.dp),
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenCommandPalette)
                .padding(horizontal = 8.dp, vertical = 12.dp)
                .testTag("top_command_palette_button"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = ">_",
                color = c.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
