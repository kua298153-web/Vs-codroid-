package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DiffLine
import com.example.model.DiffLineKind
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun DiffView(
    diffLines: List<DiffLine>,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    val hScroll = rememberScrollState()
    val addedCount = diffLines.count { it.kind == DiffLineKind.ADDED }
    val removedCount = diffLines.count { it.kind == DiffLineKind.REMOVED }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.editorBg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.panelBg)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(text = "DIFF vs HEAD", color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = "+$addedCount", color = c.diffAddedFg, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "-$removedCount", color = c.diffRemovedFg, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .horizontalScroll(hScroll),
        ) {
            items(diffLines) { line ->
                val bg = when (line.kind) {
                    DiffLineKind.ADDED -> c.diffAddedBg
                    DiffLineKind.REMOVED -> c.diffRemovedBg
                    DiffLineKind.CONTEXT -> Color.Transparent
                }
                val fg = when (line.kind) {
                    DiffLineKind.ADDED -> c.diffAddedFg
                    DiffLineKind.REMOVED -> c.diffRemovedFg
                    DiffLineKind.CONTEXT -> c.textPrimary
                }
                val marker = when (line.kind) {
                    DiffLineKind.ADDED -> "+"
                    DiffLineKind.REMOVED -> "-"
                    DiffLineKind.CONTEXT -> " "
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = (line.oldLineNo?.toString() ?: "").padStart(3),
                        color = c.lineNumber,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = (line.newLineNo?.toString() ?: "").padStart(3),
                        color = c.lineNumber,
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$marker ${line.text}",
                        color = fg,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                    )
                }
            }
        }
    }
}
