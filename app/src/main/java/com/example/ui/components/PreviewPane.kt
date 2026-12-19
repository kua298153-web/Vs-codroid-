package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.MarkdownRenderer
import com.example.model.LanguageId
import com.example.ui.theme.LocalIdeColors

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PreviewPane(
    content: String,
    language: LanguageId,
    allowJs: Boolean,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = LocalIdeColors.current
    val html = remember(content, language, isDark) {
        if (language == LanguageId.MARKDOWN) {
            MarkdownRenderer.toSafeHtml(content, isDark)
        } else {
            content
        }
    }
    Column(modifier = modifier.fillMaxSize().background(c.editorBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.panelBg)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "SANDBOXED ${language.label.uppercase()} PREVIEW",
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (allowJs && language == LanguageId.HTML) "JS enabled" else "Safe mode (JS off)",
                color = c.textMuted,
                fontSize = 11.sp,
            )
        }
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.apply {
                        javaScriptEnabled = allowJs && language == LanguageId.HTML
                        allowFileAccess = false
                        allowContentAccess = false
                        allowFileAccessFromFileURLs = false
                        allowUniversalAccessFromFileURLs = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        loadWithOverviewMode = true
                        useWideViewPort = true
                    }
                }
            },
            update = { webView ->
                webView.settings.javaScriptEnabled = allowJs && language == LanguageId.HTML
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
