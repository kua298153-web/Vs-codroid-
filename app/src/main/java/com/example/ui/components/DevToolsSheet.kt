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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.example.data.ApiResponseResult
import com.example.data.ApiTester
import com.example.data.CodeSnippet
import com.example.data.DevUtilities
import com.example.data.DeviceEnvironmentReport
import com.example.data.LanguageIntelligence
import com.example.data.LspServerDescriptor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun DevToolsDialog(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    toolchainReport: DeviceEnvironmentReport,
    lspServers: List<LspServerDescriptor>,
    onInsertSnippet: (CodeSnippet) -> Unit,
    onExportZip: () -> Unit,
    onRefreshRuntimes: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalIdeColors.current
    val tabs = listOf("API Tester", "JSON / YAML", "Regex / Encode", "Snippets", "Runtimes / LSP")

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 590.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(c.sidebarBg)
                .border(1.dp, c.border, RoundedCornerShape(14.dp)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Developer Tools", color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("devtools_close")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close developer tools", tint = c.textSecondary)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = idx == activeTab
                    Text(
                        text = label,
                        color = if (selected) c.editorBg else c.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) c.accent else c.editorBg)
                            .clickable { onSelectTab(idx) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                            .testTag("devtools_tab_$idx"),
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = c.border)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (activeTab) {
                    0 -> ApiTesterContent()
                    1 -> JsonToolsContent()
                    2 -> RegexEncodeContent()
                    3 -> SnippetsContent(onInsertSnippet = {
                        onInsertSnippet(it)
                        onDismiss()
                    })
                    else -> RuntimesContent(
                        report = toolchainReport,
                        lspServers = lspServers,
                        onRefresh = onRefreshRuntimes,
                        onExportZip = {
                            onDismiss()
                            onExportZip()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ApiTesterContent() {
    val c = LocalIdeColors.current
    val scope = rememberCoroutineScope()
    val tester = remember { ApiTester() }
    var method by remember { mutableStateOf("GET") }
    var url by remember { mutableStateOf("https://open-vsx.org/api/-/search?query=prettier&size=2") }
    var body by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var response by remember { mutableStateOf<ApiResponseResult?>(null) }

    val methods = listOf("GET", "POST", "PUT", "DELETE", "HEAD")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        methods.forEach { m ->
            val selected = m == method
            Text(
                text = m,
                color = if (selected) c.editorBg else c.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (selected) c.accent else c.editorBg)
                    .clickable { method = m }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }

    ToolBoxInput(value = url, onValueChange = { url = it }, placeholder = "https://api.example.com/status", singleLine = true)
    if (method in setOf("POST", "PUT", "DELETE")) {
        ToolBoxInput(value = body, onValueChange = { body = it }, placeholder = "{\"hello\":\"world\"}", singleLine = false)
    }

    Button(
        onClick = {
            loading = true
            scope.launch {
                response = tester.send(method, url, body)
                loading = false
            }
        },
        enabled = !loading,
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
        modifier = Modifier.fillMaxWidth().testTag("api_send_request"),
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = c.editorBg)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text("Send Real HTTP Request", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }

    response?.let { res ->
        if (res.error != null) {
            Text("Error: ${res.error}", color = c.error, fontSize = 11.5.sp, fontFamily = JetBrainsMonoFontFamily)
        } else {
            val statusColor = if (res.statusCode in 200..299) c.success else c.warning
            Text(
                text = "HTTP ${res.statusCode} ${res.statusMessage}  •  ${res.latencyMs} ms",
                color = statusColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
            )
            if (res.bodyText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.editorBg)
                        .border(1.dp, c.border, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                ) {
                    Text(res.bodyText.take(2000), color = c.textPrimary, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
                }
            }
        }
    }
}

@Composable
private fun JsonToolsContent() {
    val c = LocalIdeColors.current
    var input by remember { mutableStateOf("{\"ide\":\"VSCodroid\",\"version\":2,\"ready\":true}") }
    var result by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }

    ToolBoxInput(value = input, onValueChange = { input = it }, placeholder = "Paste JSON…", singleLine = false)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            onClick = {
                runCatching {
                    val trimmed = input.trim()
                    val formatted = if (trimmed.startsWith("[")) JSONArray(trimmed).toString(2) else JSONObject(trimmed).toString(2)
                    input = formatted
                    result = "Valid JSON (pretty-printed)"
                    isError = false
                }.onFailure {
                    result = "Invalid JSON: ${it.message}"
                    isError = true
                }
            },
            modifier = Modifier.weight(1f),
        ) { Text("Format", color = c.textPrimary, fontSize = 11.5.sp) }

        OutlinedButton(
            onClick = {
                runCatching {
                    val trimmed = input.trim()
                    val minified = if (trimmed.startsWith("[")) JSONArray(trimmed).toString() else JSONObject(trimmed).toString()
                    input = minified
                    result = "Minified (${minified.length} chars)"
                    isError = false
                }.onFailure {
                    result = "Invalid JSON: ${it.message}"
                    isError = true
                }
            },
            modifier = Modifier.weight(1f),
        ) { Text("Minify", color = c.textPrimary, fontSize = 11.5.sp) }

        OutlinedButton(
            onClick = {
                val issues = DevUtilities.validateYamlBasic(input)
                if (issues.isEmpty()) {
                    result = "Basic YAML indentation/mapping looks valid"
                    isError = false
                } else {
                    result = issues.take(4).joinToString("\n")
                    isError = true
                }
            },
            modifier = Modifier.weight(1f),
        ) { Text("YAML", color = c.textPrimary, fontSize = 11.5.sp) }
    }
    if (result.isNotBlank()) {
        Text(result, color = if (isError) c.error else c.success, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
    }
}

@Composable
private fun RegexEncodeContent() {
    val c = LocalIdeColors.current
    var pattern by remember { mutableStateOf("\\b[A-Z][a-z]+\\b") }
    var sample by remember { mutableStateOf("VSCodroid runs Kotlin on Android") }
    var regexOutput by remember { mutableStateOf("") }
    var codecInput by remember { mutableStateOf("hello=vscodroid&mode=ide") }
    var codecOutput by remember { mutableStateOf("") }

    Text("REGEX TESTER", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    ToolBoxInput(value = pattern, onValueChange = { pattern = it }, placeholder = "Regex pattern…", singleLine = true)
    ToolBoxInput(value = sample, onValueChange = { sample = it }, placeholder = "Test input text…", singleLine = false)
    Button(
        onClick = {
            val res = DevUtilities.testRegex(pattern, sample)
            regexOutput = when {
                res.error != null -> "Error: ${res.error}"
                res.matches.isEmpty() -> "No matches."
                else -> "${res.matches.size} match(es):\n" + res.matches.take(8).joinToString("\n")
            }
        },
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
        modifier = Modifier.fillMaxWidth().testTag("regex_run_button"),
    ) { Text("Test Pattern", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    if (regexOutput.isNotBlank()) {
        Text(regexOutput, color = c.textPrimary, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
    }

    HorizontalDivider(thickness = 0.5.dp, color = c.border)
    Text("BASE64 / URL / HASH", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    ToolBoxInput(value = codecInput, onValueChange = { codecInput = it }, placeholder = "Text to encode or hash…", singleLine = false)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        OutlinedButton(onClick = { codecOutput = DevUtilities.encodeBase64(codecInput) }) {
            Text("B64 Enc", color = c.textPrimary, fontSize = 11.sp)
        }
        OutlinedButton(onClick = {
            codecOutput = DevUtilities.decodeBase64(codecInput).getOrElse { "Invalid Base64: ${it.message}" }
        }) { Text("B64 Dec", color = c.textPrimary, fontSize = 11.sp) }
        OutlinedButton(onClick = { codecOutput = DevUtilities.encodeUrl(codecInput) }) {
            Text("URL Enc", color = c.textPrimary, fontSize = 11.sp)
        }
        OutlinedButton(onClick = {
            codecOutput = DevUtilities.decodeUrl(codecInput).getOrElse { "Invalid URL: ${it.message}" }
        }) { Text("URL Dec", color = c.textPrimary, fontSize = 11.sp) }
        OutlinedButton(onClick = { codecOutput = "SHA-256: ${DevUtilities.hashDigest(codecInput, "SHA-256")}" }) {
            Text("SHA-256", color = c.textPrimary, fontSize = 11.sp)
        }
    }
    if (codecOutput.isNotBlank()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(c.editorBg)
                .border(1.dp, c.border, RoundedCornerShape(6.dp))
                .padding(8.dp),
        ) {
            Text(codecOutput, color = c.success, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
        }
    }
}

@Composable
private fun SnippetsContent(onInsertSnippet: (CodeSnippet) -> Unit) {
    val c = LocalIdeColors.current
    LanguageIntelligence.builtInSnippets.forEach { snippet ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(c.editorBg)
                .border(1.dp, c.border, RoundedCornerShape(8.dp))
                .clickable { onInsertSnippet(snippet) }
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(snippet.title, color = c.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Text("${snippet.language.label} • ${snippet.prefix}", color = c.accent, fontSize = 10.5.sp, fontFamily = JetBrainsMonoFontFamily)
            }
            Text(snippet.body.lines().firstOrNull().orEmpty(), color = c.textMuted, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
        }
    }
}

@Composable
private fun RuntimesContent(
    report: DeviceEnvironmentReport,
    lspServers: List<LspServerDescriptor>,
    onRefresh: () -> Unit,
    onExportZip: () -> Unit,
) {
    val c = LocalIdeColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.editorBg)
            .border(1.dp, c.border, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("DEVICE ENVIRONMENT (LIVE PROBE)", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        Text("ABIs: ${report.abis}", color = c.textPrimary, fontSize = 11.5.sp, fontFamily = JetBrainsMonoFontFamily)
        Text("Android API: ${report.androidApi} • Max Heap: ${report.maxHeapMb} MB • Free: ${report.freeStorageMb} MB", color = c.textSecondary, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onRefresh, modifier = Modifier.weight(1f)) {
            Text("Re-probe Tools", color = c.textPrimary, fontSize = 11.5.sp)
        }
        Button(
            onClick = onExportZip,
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
            modifier = Modifier.weight(1f).testTag("export_zip_button"),
        ) {
            Text("Export ZIP", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    report.tools.forEach { t ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(c.editorBg)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (t.installed) "OK" else "--",
                color = if (t.installed) c.success else c.textMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(t.name, color = c.textPrimary, fontSize = 12.sp)
                Text(if (t.installed) t.path else t.detail, color = c.textMuted, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }
    }

    HorizontalDivider(thickness = 0.5.dp, color = c.border)
    Text("LANGUAGE SERVERS (LSP PROBE)", color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
    lspServers.forEach { srv ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(c.editorBg)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (srv.installed) "LSP" else "HEU",
                color = if (srv.installed) c.success else c.warning,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("${srv.language} — ${srv.serverName}", color = c.textPrimary, fontSize = 11.5.sp)
                Text(if (srv.installed) srv.path else srv.modeLabel, color = c.textMuted, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily)
            }
        }
    }
}

@Composable
private fun ToolBoxInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
) {
    val c = LocalIdeColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (singleLine) 38.dp else 72.dp, max = 140.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(c.editorBg)
            .border(1.dp, c.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, color = c.textMuted, fontSize = 11.5.sp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(color = c.textPrimary, fontSize = 11.5.sp, fontFamily = JetBrainsMonoFontFamily),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun GoToLineDialog(
    maxLine: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalIdeColors.current
    var text by remember { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.sidebarBg)
                .border(1.dp, c.border, RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Go to Line (1–$maxLine)", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            ToolBoxInput(value = text, onValueChange = { text = it.filter(Char::isDigit) }, placeholder = "Line number…", singleLine = true)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        val line = text.toIntOrNull()?.coerceIn(1, maxLine.coerceAtLeast(1)) ?: 1
                        onJump(line)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.editorBg),
                ) { Text("Jump") }
            }
        }
    }
}
