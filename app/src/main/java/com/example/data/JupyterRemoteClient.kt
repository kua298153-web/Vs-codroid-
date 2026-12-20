package com.example.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class JupyterConnectionStatus(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    ERROR("Error"),
}

data class JupyterServerConfig(
    val baseUrl: String,
    val token: String = "",
    val kernelName: String = "python3",
    val allowInsecureLocalhost: Boolean = true,
)

data class JupyterConnectionState(
    val status: JupyterConnectionStatus = JupyterConnectionStatus.DISCONNECTED,
    val serverUrl: String = "",
    val kernelId: String = "",
    val kernelState: String = "unknown",
    val lastError: String = "",
)

/**
 * Gate C (Remote) — Real Jupyter Server REST + WebSocket client implementing Jupyter Messaging
 * Protocol v5.3 (`execute_request`, `stream`, `execute_result`, `display_data`, `error`, `status`).
 *
 * Security rules:
 * - Enforces HTTPS/WSS for remote servers (HTTP/WS allowed only for localhost/loopback when enabled).
 * - Never persists tokens in logs or error messages; keeps token in memory only.
 */
class JupyterRemoteClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build(),
) {

    private val _state = MutableStateFlow(JupyterConnectionState())
    val state: StateFlow<JupyterConnectionState> = _state.asStateFlow()

    @Volatile
    private var config: JupyterServerConfig? = null
    @Volatile
    private var webSocket: WebSocket? = null
    private val sessionId = UUID.randomUUID().toString()
    private val pendingOutputs = ConcurrentHashMap<String, MutableList<NotebookOutputItem>>()
    private val pendingDeferreds = ConcurrentHashMap<String, CompletableDeferred<KernelExecutionResult>>()

    fun validateServerUrl(rawUrl: String, allowInsecureLocalhost: Boolean): Result<String> = runCatching {
        val trimmed = rawUrl.trim().trimEnd('/')
        require(trimmed.isNotEmpty()) { "Server URL cannot be empty" }
        val uri = URI(trimmed)
        val scheme = uri.scheme?.lowercase() ?: error("Missing URL scheme (use https://)")
        val host = uri.host?.lowercase() ?: error("Missing host in server URL")
        val isLocal = host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "10.0.2.2"
        when (scheme) {
            "https" -> Unit
            "http" -> require(isLocal && allowInsecureLocalhost) {
                "Remote Jupyter servers must use HTTPS (HTTP only allowed for localhost)"
            }
            else -> error("Unsupported URL scheme: $scheme")
        }
        trimmed
    }

    suspend fun connect(cfg: JupyterServerConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = validateServerUrl(cfg.baseUrl, cfg.allowInsecureLocalhost).getOrThrow()
            _state.value = JupyterConnectionState(JupyterConnectionStatus.CONNECTING, cleanBase)

            val payload = JSONObject().put("name", cfg.kernelName).toString()
            val req = Request.Builder()
                .url("$cleanBase/api/kernels")
                .apply {
                    if (cfg.token.isNotBlank()) header("Authorization", "token ${cfg.token}")
                }
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            val kernelId = httpClient.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "Jupyter /api/kernels failed: HTTP ${resp.code}" }
                val json = JSONObject(resp.body?.string().orEmpty())
                json.getString("id")
            }

            config = cfg.copy(baseUrl = cleanBase)
            openChannelsWebSocket(cleanBase, kernelId, cfg.token)
            _state.value = JupyterConnectionState(
                status = JupyterConnectionStatus.CONNECTED,
                serverUrl = cleanBase,
                kernelId = kernelId,
                kernelState = "idle",
            )
            kernelId
        }.onFailure { err ->
            _state.value = JupyterConnectionState(
                status = JupyterConnectionStatus.ERROR,
                serverUrl = cfg.baseUrl,
                lastError = SecurityGuards.redactSecrets(err.message ?: "Connection failed"),
            )
        }
    }

    suspend fun executeCell(code: String, executionCount: Int, timeoutMs: Long = 30_000L): KernelExecutionResult {
        val ws = webSocket ?: return KernelExecutionResult(
            executionCount = executionCount,
            outputs = listOf(errorItem("NotConnected", "No active remote Jupyter kernel connection.")),
            ok = false,
            kernelBackend = "jupyter-remote",
        )
        val msgId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<KernelExecutionResult>()
        pendingOutputs[msgId] = mutableListOf()
        pendingDeferreds[msgId] = deferred

        val frame = buildExecuteRequestJson(msgId, sessionId, code)
        val sent = ws.send(frame)
        if (!sent) {
            pendingOutputs.remove(msgId)
            pendingDeferreds.remove(msgId)
            return KernelExecutionResult(
                executionCount,
                listOf(errorItem("WebSocketError", "Failed to send execute_request frame.")),
                false,
                "jupyter-remote",
            )
        }

        return try {
            withTimeout(timeoutMs) { deferred.await() }
        } catch (e: Exception) {
            pendingOutputs.remove(msgId)
            pendingDeferreds.remove(msgId)
            KernelExecutionResult(
                executionCount,
                listOf(errorItem("TimeoutError", "Remote kernel timed out after ${timeoutMs / 1000}s.")),
                false,
                "jupyter-remote",
            )
        }
    }

    suspend fun interruptKernel(): Result<Unit> = withContext(Dispatchers.IO) {
        val cfg = config ?: return@withContext Result.failure(IllegalStateException("Disconnected"))
        val kid = _state.value.kernelId
        runCatching {
            val req = Request.Builder()
                .url("${cfg.baseUrl}/api/kernels/$kid/interrupt")
                .apply { if (cfg.token.isNotBlank()) header("Authorization", "token ${cfg.token}") }
                .post("{}".toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { check(it.isSuccessful) { "Interrupt HTTP ${it.code}" } }
        }
    }

    suspend fun restartKernel(): Result<Unit> = withContext(Dispatchers.IO) {
        val cfg = config ?: return@withContext Result.failure(IllegalStateException("Disconnected"))
        val kid = _state.value.kernelId
        runCatching {
            val req = Request.Builder()
                .url("${cfg.baseUrl}/api/kernels/$kid/restart")
                .apply { if (cfg.token.isNotBlank()) header("Authorization", "token ${cfg.token}") }
                .post("{}".toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { check(it.isSuccessful) { "Restart HTTP ${it.code}" } }
        }
    }

    suspend fun disconnect(): Unit = withContext(Dispatchers.IO) {
        val cfg = config
        val kid = _state.value.kernelId
        webSocket?.close(1000, "Client closed")
        webSocket = null
        pendingDeferreds.values.forEach { it.cancel() }
        pendingDeferreds.clear()
        pendingOutputs.clear()
        if (cfg != null && kid.isNotBlank()) {
            runCatching {
                val req = Request.Builder()
                    .url("${cfg.baseUrl}/api/kernels/$kid")
                    .apply { if (cfg.token.isNotBlank()) header("Authorization", "token ${cfg.token}") }
                    .delete()
                    .build()
                httpClient.newCall(req).execute().close()
            }
        }
        config = null
        _state.value = JupyterConnectionState(JupyterConnectionStatus.DISCONNECTED)
    }

    private fun openChannelsWebSocket(baseHttpUrl: String, kernelId: String, token: String) {
        val wsBase = when {
            baseHttpUrl.startsWith("https://", ignoreCase = true) -> "wss://" + baseHttpUrl.substring(8)
            baseHttpUrl.startsWith("http://", ignoreCase = true) -> "ws://" + baseHttpUrl.substring(7)
            else -> baseHttpUrl
        }
        val wsUrl = "$wsBase/api/kernels/$kernelId/channels?session_id=$sessionId"
        val req = Request.Builder()
            .url(wsUrl)
            .apply { if (token.isNotBlank()) header("Authorization", "token $token") }
            .build()

        webSocket = httpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _state.value = _state.value.copy(
                    status = JupyterConnectionStatus.ERROR,
                    lastError = SecurityGuards.redactSecrets(t.message ?: "WebSocket failure"),
                )
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (_state.value.status == JupyterConnectionStatus.CONNECTED) {
                    _state.value = _state.value.copy(status = JupyterConnectionStatus.DISCONNECTED)
                }
            }
        })
    }

    internal fun handleIncomingMessage(rawJson: String) {
        val msg = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        val msgType = msg.optString("msg_type").ifBlank {
            msg.optJSONObject("header")?.optString("msg_type").orEmpty()
        }
        val parentMsgId = msg.optJSONObject("parent_header")?.optString("msg_id").orEmpty()
        val content = msg.optJSONObject("content") ?: JSONObject()

        when (msgType) {
            "status" -> {
                val execState = content.optString("execution_state", "unknown")
                _state.value = _state.value.copy(kernelState = execState)
            }
            "stream" -> {
                val name = content.optString("name", "stdout")
                val text = SecurityGuards.redactSecrets(content.optString("text", ""))
                val raw = JSONObject().put("output_type", "stream").put("name", name).put("text", text)
                pendingOutputs[parentMsgId]?.add(NotebookOutputItem("stream", text, name, rawJson = raw.toString()))
            }
            "execute_result", "display_data" -> {
                val data = content.optJSONObject("data") ?: JSONObject()
                val plain = SecurityGuards.redactSecrets(data.optString("text/plain", ""))
                val raw = JSONObject().put("output_type", msgType).put("data", data)
                pendingOutputs[parentMsgId]?.add(
                    NotebookOutputItem(
                        outputType = msgType,
                        text = plain,
                        htmlPresent = data.has("text/html"),
                        svgPresent = data.has("image/svg+xml"),
                        imagePngBase64 = data.optString("image/png", "").takeIf { it.isNotBlank() },
                        imageJpegBase64 = data.optString("image/jpeg", "").takeIf { it.isNotBlank() },
                        rawJson = raw.toString(),
                    )
                )
            }
            "error" -> {
                val ename = content.optString("ename", "Error")
                val evalue = SecurityGuards.redactSecrets(content.optString("evalue", ""))
                val tbArr = content.optJSONArray("traceback") ?: JSONArray()
                val tb = (0 until tbArr.length()).joinToString("\n") { SecurityGuards.redactSecrets(tbArr.optString(it)) }
                val raw = JSONObject().put("output_type", "error").put("ename", ename).put("evalue", evalue).put("traceback", tbArr)
                pendingOutputs[parentMsgId]?.add(
                    NotebookOutputItem("error", tb.ifBlank { "$ename: $evalue" }, errorName = ename, errorValue = evalue, rawJson = raw.toString())
                )
            }
            "execute_reply" -> {
                val deferred = pendingDeferreds.remove(parentMsgId) ?: return
                val outputs = pendingOutputs.remove(parentMsgId)?.toList().orEmpty()
                val status = content.optString("status", "ok")
                val execCount = content.optInt("execution_count", 0)
                deferred.complete(
                    KernelExecutionResult(
                        executionCount = execCount,
                        outputs = outputs,
                        ok = status == "ok",
                        kernelBackend = "jupyter-remote",
                    )
                )
            }
        }
    }

    companion object {
        fun buildExecuteRequestJson(msgId: String, sessionId: String, code: String): String {
            val isoDate = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date())
            val header = JSONObject()
                .put("msg_id", msgId)
                .put("username", "vscodroid")
                .put("session", sessionId)
                .put("date", isoDate)
                .put("msg_type", "execute_request")
                .put("version", "5.3")
            val content = JSONObject()
                .put("code", code)
                .put("silent", false)
                .put("store_history", true)
                .put("user_expressions", JSONObject())
                .put("allow_stdin", false)
                .put("stop_on_error", true)
            return JSONObject()
                .put("header", header)
                .put("parent_header", JSONObject())
                .put("metadata", JSONObject())
                .put("content", content)
                .put("channel", "shell")
                .toString()
        }

        private fun errorItem(name: String, value: String): NotebookOutputItem {
            val raw = JSONObject().put("output_type", "error").put("ename", name).put("evalue", value)
                .put("traceback", JSONArray().put("$name: $value"))
            return NotebookOutputItem("error", "$name: $value", errorName = name, errorValue = value, rawJson = raw.toString())
        }
    }
}
