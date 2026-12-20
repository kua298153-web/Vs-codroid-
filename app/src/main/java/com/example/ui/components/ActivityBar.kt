package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ActivityTab
import com.example.ui.theme.LocalIdeColors

@Composable
fun ActivityBar(
    activeTab: ActivityTab,
    sidebarVisible: Boolean,
    gitChangeCount: Int,
    onSelectTab: (ActivityTab) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Column(
        modifier = modifier
            .width(48.dp)
            .fillMaxHeight()
            .background(c.activityBarBg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ActivityTab.entries.forEach { tab ->
                val isSelected = sidebarVisible && activeTab == tab
                val icon: ImageVector = when (tab) {
                    ActivityTab.EXPLORER -> if (isSelected) Icons.Filled.FolderCopy else Icons.Outlined.FolderCopy
                    ActivityTab.SEARCH -> if (isSelected) Icons.Filled.Search else Icons.Outlined.Search
                    ActivityTab.SOURCE_CONTROL -> if (isSelected) Icons.Filled.AccountTree else Icons.Outlined.AccountTree
                    ActivityTab.RUN_DEBUG -> if (isSelected) Icons.Filled.BugReport else Icons.Outlined.BugReport
                    ActivityTab.EXTENSIONS -> if (isSelected) Icons.Filled.Extension else Icons.Outlined.Extension
                    ActivityTab.OUTLINE -> if (isSelected) Icons.Filled.ListAlt else Icons.Outlined.ListAlt
                    ActivityTab.NOTEBOOKS -> if (isSelected) Icons.Filled.Science else Icons.Outlined.Science
                    ActivityTab.AI_CHAT -> if (isSelected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
                }
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(2.5.dp)
                                .height(26.dp)
                                .background(c.accent)
                        )
                    }
                    IconButton(
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.testTag("activity_${tab.name.lowercase()}"),
                    ) {
                        Box {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = if (isSelected) c.textPrimary else c.textMuted,
                                modifier = Modifier.size(21.dp),
                            )
                            if (tab == ActivityTab.SOURCE_CONTROL && gitChangeCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(15.dp)
                                        .background(c.accent, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = gitChangeCount.coerceAtMost(9).toString(),
                                        color = c.editorBg,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier.padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(4.dp))
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("activity_settings"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Settings",
                    tint = c.textMuted,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
