package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun StatusBar(
    branchName: String,
    errorCount: Int,
    warningCount: Int,
    cursorLine: Int,
    cursorCol: Int,
    languageLabel: String,
    tabSize: Int,
    useCrlf: Boolean,
    themeName: String,
    onBranchClick: () -> Unit,
    onProblemsClick: () -> Unit,
    onCursorClick: () -> Unit,
    onToggleEol: () -> Unit,
    onThemeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(26.dp)
            .background(c.statusBarBg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onBranchClick)
                .testTag("status_branch"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.AccountTree,
                contentDescription = "Current branch",
                tint = c.statusBarFg,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = branchName,
                color = c.statusBarFg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Row(
            modifier = Modifier
                .clickable(onClick = onProblemsClick)
                .testTag("status_problems"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "Errors",
                tint = c.statusBarFg,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(text = "$errorCount", color = c.statusBarFg, fontSize = 11.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "Warnings",
                tint = c.statusBarFg,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(text = "$warningCount", color = c.statusBarFg, fontSize = 11.sp)
        }

        Text(
            text = "Ln $cursorLine, Col $cursorCol",
            color = c.statusBarFg,
            fontSize = 11.sp,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier
                .clickable(onClick = onCursorClick)
                .testTag("status_cursor"),
        )

        Text(text = "Spaces: $tabSize", color = c.statusBarFg, fontSize = 11.sp)
        Text(
            text = if (useCrlf) "CRLF" else "LF",
            color = c.statusBarFg,
            fontSize = 11.sp,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier
                .clickable(onClick = onToggleEol)
                .testTag("status_eol"),
        )
        Text(text = "UTF-8", color = c.statusBarFg, fontSize = 11.sp)
        Text(text = languageLabel, color = c.statusBarFg, fontSize = 11.sp, fontWeight = FontWeight.Medium)

        Text(
            text = themeName,
            color = c.statusBarFg,
            fontSize = 11.sp,
            modifier = Modifier
                .clickable(onClick = onThemeClick)
                .testTag("status_theme"),
        )
    }
}
