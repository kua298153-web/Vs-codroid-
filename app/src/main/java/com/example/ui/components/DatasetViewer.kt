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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DatasetEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun DatasetViewer(
    fileName: String,
    content: String,
    onToggleRaw: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    val preview = remember(fileName, content) { DatasetEngine.parseAuto(fileName, content) }
    var filterQuery by remember { mutableStateOf("") }
    var sortCol by remember { mutableStateOf<Int?>(null) }
    var sortAsc by remember { mutableStateOf(true) }
    var showProfiles by remember { mutableStateOf(false) }

    val displayedRows = remember(preview, filterQuery, sortCol, sortAsc) {
        DatasetEngine.filterAndSort(preview, filterQuery, sortCol, sortAsc)
    }

    Column(modifier = modifier.fillMaxSize().background(c.editorBg)) {
        // Header toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.panelBg)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${preview.format} • ${displayedRows.size}/${preview.totalRowsScanned} rows • ${preview.columns.size} cols" +
                    if (preview.truncated) " (capped ${DatasetEngine.DEFAULT_MAX_ROWS})" else "",
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
            )
            Text(
                text = if (showProfiles) "Table View" else "Column Profile",
                color = c.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.accentSoft)
                    .clickable { showProfiles = !showProfiles }
                    .padding(horizontal = 8.dp, vertical = 5.dp)
                    .testTag("dataset_profile_toggle"),
            )
            Text(
                text = "Raw Text",
                color = c.textSecondary,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .border(0.5.dp, c.border, RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleRaw)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = c.border)

        if (!showProfiles) {
            // Search filter bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(c.sidebarBg)
                    .border(0.5.dp, c.border, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                if (filterQuery.isEmpty()) {
                    Text("Filter rows…", color = c.textMuted, fontSize = 11.5.sp)
                }
                BasicTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = c.textPrimary, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth().testTag("dataset_filter_input"),
                )
            }
        }

        if (preview.columns.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No tabular rows found in $fileName.", color = c.textMuted, fontSize = 12.sp)
            }
            return@Column
        }

        if (showProfiles) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(preview.profiles) { p ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.sidebarBg)
                            .border(0.5.dp, c.border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.name, color = c.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(p.inferredType.uppercase(), color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily)
                        }
                        Text(
                            text = "Missing: ${p.missingCount}/${p.totalCount}  •  Distinct: ${p.distinctCount}  •  Sample: ${p.sample.ifBlank { "—" }}",
                            color = c.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                        )
                        if (p.minValue != null && p.maxValue != null) {
                            Text(
                                text = "Min: ${DatasetEngine.formatDouble(p.minValue)}  •  Max: ${DatasetEngine.formatDouble(p.maxValue)}  •  Mean: ${DatasetEngine.formatDouble(p.meanValue)}",
                                color = c.success,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                            )
                        }
                    }
                }
            }
        } else {
            val hScroll = rememberScrollState()
            Column(modifier = Modifier.weight(1f).fillMaxWidth().horizontalScroll(hScroll)) {
                // Header row (tap to sort)
                Row(modifier = Modifier.background(c.panelBg)) {
                    preview.columns.forEachIndexed { idx, col ->
                        val arrow = if (sortCol == idx) if (sortAsc) " ▲" else " ▼" else ""
                        Text(
                            text = "$col$arrow",
                            color = if (sortCol == idx) c.accent else c.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .width(120.dp)
                                .border(0.5.dp, c.border)
                                .clickable {
                                    if (sortCol == idx) sortAsc = !sortAsc else {
                                        sortCol = idx
                                        sortAsc = true
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                        )
                    }
                }
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(displayedRows) { row ->
                        Row {
                            preview.columns.indices.forEach { idx ->
                                val cell = row.getOrElse(idx) { "" }
                                Text(
                                    text = cell.ifEmpty { "null" },
                                    color = if (cell.isEmpty()) c.textMuted else c.textPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .width(120.dp)
                                        .border(0.25.dp, c.border.copy(alpha = 0.5f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}
