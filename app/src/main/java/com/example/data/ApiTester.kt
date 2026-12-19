package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ApiResponseResult(
    val statusCode: Int,
    val statusMessage: String,
    val latencyMs: Long,
    val headersText: String,
    val bodyText: String,
    val error: String? = null,
)

class ApiTester {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun send(
        method: String,
        rawUrl: String,
        body: String = "",
        contentType: String = "application/json",
    ): ApiResponseResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!SecurityGuards.isSafeHttpUrl(url)) {
            return@withContext ApiResponseResult(
                statusCode = 0,
                statusMessage = "Blocked",
                latencyMs = 0,
                headersText = "",
                bodyText = "",
                error = "Only valid http:// or https:// URLs are allowed.",
            )
        }

        val start = System.currentTimeMillis()
        try {
            val builder = Request.Builder().url(url)
            val upper = method.uppercase()
            when (upper) {
                "GET" -> builder.get()
                "HEAD" -> builder.head()
                "DELETE" -> if (body.isBlank()) builder.delete() else builder.delete(body.toRequestBody(contentType.toMediaTypeOrNull()))
                "POST", "PUT", "PATCH" -> builder.method(upper, body.toRequestBody(contentType.toMediaTypeOrNull()))
                else -> builder.get()
            }
            client.newCall(builder.build()).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                val rawBody = resp.body?.source()?.let { src ->
                    src.request(131_072L)
                    val buffer = src.buffer.snapshot()
                    buffer.utf8()
                }.orEmpty()
                val formatted = prettyPrintIfJson(rawBody)
                val headers = resp.headers.toMultimap().entries.joinToString("\n") { (k, v) ->
                    "$k: ${SecurityGuards.redactSecrets(v.joinToString(", "))}"
                }
                ApiResponseResult(
                    statusCode = resp.code,
                    statusMessage = resp.message,
                    latencyMs = elapsed,
                    headersText = headers,
                    bodyText = formatted,
                )
            }
        } catch (e: Exception) {
            ApiResponseResult(
                statusCode = 0,
                statusMessage = "Error",
                latencyMs = System.currentTimeMillis() - start,
                headersText = "",
                bodyText = "",
                error = e.message ?: "Request failed",
            )
        }
    }

    private fun prettyPrintIfJson(raw: String): String {
        val trimmed = raw.trim()
        return runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed).toString(2)
                trimmed.startsWith("[") -> JSONArray(trimmed).toString(2)
                else -> raw
            }
        }.getOrDefault(raw)
    }
}
