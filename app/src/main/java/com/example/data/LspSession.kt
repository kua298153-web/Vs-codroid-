package com.example.data

import com.example.model.Diagnostic
import com.example.model.DiagnosticSeverity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class LspPosition(val line: Int, val character: Int)

data class LspCompletionItem(
    val label: String,
    val detail: String = "",
    val insertText: String = label,
    val kind: Int = 0,
)

data class LspLocation(
    val uri: String,
    val line: Int,
    val character: Int,
)

/**
 * Full async JSON-RPC 2.0 Language Server Protocol (LSP) session transport operating over any
 * [InputStream]/[OutputStream] pair (stdio subprocess or piped streams in tests).
 *
 * Implements:
 * - initialize / initialized handshake
 * - textDocument/didOpen, didChange (full sync), didClose with incrementing document versions
 * - textDocument/completion, hover, definition, references
 * - textDocument/publishDiagnostics notifications
 * - request ID correlation, $/cancelRequest, error propagation, clean shutdown/exit
 */
class LspSession(
    private val inputStream: InputStream,
    private val outputStream: OutputStream,
    private val serverLabel: String = "lsp",
) : Closeable {

    private val nextRequestId = AtomicInteger(1)
    private val running = AtomicBoolean(false)
    private val writeLock = Any()
    private val pendingRequests = ConcurrentHashMap<Int, CompletableDeferred<JSONObject>>()
    private val docVersions = ConcurrentHashMap<String, Int>()
    private val diagnosticsListeners = CopyOnWriteArrayList<(String, List<Diagnostic>) -> Unit>()

    @Volatile
    var serverCapabilitiesJson: String = "{}"
        private set

    @Volatile
    var initialized: Boolean = false
        private set

    private var readerThread: Thread? = null

    fun addDiagnosticsListener(listener: (uri: String, diagnostics: List<Diagnostic>) -> Unit) {
        diagnosticsListeners.add(listener)
    }

    fun startReader() {
        if (!running.compareAndSet(false, true)) return
        readerThread = Thread({
            var carry = ByteArray(0)
            val readBuf = ByteArray(8192)
            try {
                while (running.get()) {
                    val n = inputStream.read(readBuf)
                    if (n < 0) break
                    val combined = ByteArrayOutputStream(carry.size + n).apply {
                        write(carry)
                        write(readBuf, 0, n)
                    }.toByteArray()
                    val (frames, remaining) = LspClient.decodeFrames(combined)
                    carry = remaining
                    frames.forEach { handleIncomingFrame(it) }
                }
            } catch (_: Exception) {
                // Stream closed during teardown
            } finally {
                running.set(false)
                val err = IllegalStateException("LSP transport closed ($serverLabel)")
                pendingRequests.values.forEach { it.completeExceptionally(err) }
                pendingRequests.clear()
            }
        }, "vscodroid-lsp-reader-$serverLabel").apply {
            isDaemon = true
            start()
        }
    }

    suspend fun initialize(rootUri: String, timeoutMs: Long = 10_000L): Result<JSONObject> = runCatching {
        startReader()
        val params = JSONObject()
            .put("processId", JSONObject.NULL)
            .put("rootUri", rootUri)
            .put(
                "capabilities",
                JSONObject().put(
                    "textDocument",
                    JSONObject()
                        .put("synchronization", JSONObject().put("didSave", true))
                        .put("completion", JSONObject().put("dynamicRegistration", false))
                        .put("hover", JSONObject().put("contentFormat", JSONArray().put("plaintext").put("markdown")))
                        .put("publishDiagnostics", JSONObject().put("relatedInformation", false)),
                ),
            )
        val resp = sendRequest("initialize", params, timeoutMs)
        val result = resp.optJSONObject("result") ?: JSONObject()
        serverCapabilitiesJson = (result.optJSONObject("capabilities") ?: JSONObject()).toString()
        sendNotification("initialized", JSONObject())
        initialized = true
        result
    }

    fun didOpen(uri: String, languageId: String, text: String) {
        val version = 1
        docVersions[uri] = version
        val params = JSONObject().put(
            "textDocument",
            JSONObject()
                .put("uri", uri)
                .put("languageId", languageId)
                .put("version", version)
                .put("text", text),
        )
        sendNotification("textDocument/didOpen", params)
    }

    fun didChange(uri: String, newText: String) {
        val nextVer = (docVersions[uri] ?: 0) + 1
        docVersions[uri] = nextVer
        val params = JSONObject()
            .put("textDocument", JSONObject().put("uri", uri).put("version", nextVer))
            .put("contentChanges", JSONArray().put(JSONObject().put("text", newText)))
        sendNotification("textDocument/didChange", params)
    }

    fun didClose(uri: String) {
        docVersions.remove(uri)
        sendNotification(
            "textDocument/didClose",
            JSONObject().put("textDocument", JSONObject().put("uri", uri)),
        )
    }

    suspend fun completion(uri: String, position: LspPosition, timeoutMs: Long = 5_000L): List<LspCompletionItem> {
        val params = textDocPositionParams(uri, position)
        val resp = runCatching { sendRequest("textDocument/completion", params, timeoutMs) }.getOrNull() ?: return emptyList()
        val rawResult = resp.opt("result") ?: return emptyList()
        val itemsArr = when (rawResult) {
            is JSONArray -> rawResult
            is JSONObject -> rawResult.optJSONArray("items") ?: JSONArray()
            else -> JSONArray()
        }
        return (0 until itemsArr.length()).mapNotNull { idx ->
            val obj = itemsArr.optJSONObject(idx) ?: return@mapNotNull null
            val label = obj.optString("label", "")
            if (label.isEmpty()) null else LspCompletionItem(
                label = label,
                detail = obj.optString("detail", ""),
                insertText = obj.optString("insertText", label).ifBlank { label },
                kind = obj.optInt("kind", 0),
            )
        }
    }

    suspend fun hover(uri: String, position: LspPosition, timeoutMs: Long = 5_000L): String? {
        val resp = runCatching {
            sendRequest("textDocument/hover", textDocPositionParams(uri, position), timeoutMs)
        }.getOrNull() ?: return null
        val contents = resp.optJSONObject("result")?.opt("contents") ?: return null
        return when (contents) {
            is String -> contents
            is JSONObject -> contents.optString("value", "").takeIf { it.isNotBlank() }
            is JSONArray -> (0 until contents.length()).joinToString("\n") { i ->
                val e = contents.opt(i)
                if (e is JSONObject) e.optString("value", "") else e?.toString().orEmpty()
            }.takeIf { it.isNotBlank() }
            else -> null
        }
    }

    suspend fun definition(uri: String, position: LspPosition, timeoutMs: Long = 5_000L): List<LspLocation> {
        return parseLocationsResponse(
            runCatching { sendRequest("textDocument/definition", textDocPositionParams(uri, position), timeoutMs) }.getOrNull()
        )
    }

    suspend fun references(
        uri: String,
        position: LspPosition,
        includeDeclaration: Boolean = true,
        timeoutMs: Long = 5_000L,
    ): List<LspLocation> {
        val params = textDocPositionParams(uri, position)
            .put("context", JSONObject().put("includeDeclaration", includeDeclaration))
        return parseLocationsResponse(
            runCatching { sendRequest("textDocument/references", params, timeoutMs) }.getOrNull()
        )
    }

    fun cancelRequest(requestId: Int) {
        pendingRequests.remove(requestId)?.cancel()
        sendNotification("$/cancelRequest", JSONObject().put("id", requestId))
    }

    suspend fun shutdownAndExit(timeoutMs: Long = 3_000L) {
        if (running.get()) {
            runCatching { sendRequest("shutdown", JSONObject.NULL, timeoutMs) }
            runCatching { sendNotification("exit", JSONObject()) }
        }
        close()
    }

    override fun close() {
        running.set(false)
        initialized = false
        runCatching { outputStream.close() }
        runCatching { inputStream.close() }
        readerThread?.interrupt()
    }

    suspend fun sendRequest(method: String, params: Any?, timeoutMs: Long = 8_000L): JSONObject {
        val id = nextRequestId.getAndIncrement()
        val deferred = CompletableDeferred<JSONObject>()
        pendingRequests[id] = deferred

        val msg = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", id)
            .put("method", method)
            .put("params", params ?: JSONObject.NULL)
        writeFrame(msg.toString())

        return try {
            withTimeout(timeoutMs) {
                val resp = deferred.await()
                if (resp.has("error") && !resp.isNull("error")) {
                    val errObj = resp.optJSONObject("error")
                    error("LSP error ${errObj?.optInt("code")}: ${errObj?.optString("message")}")
                }
                resp
            }
        } finally {
            pendingRequests.remove(id)
        }
    }

    fun sendNotification(method: String, params: Any?) {
        val msg = JSONObject()
            .put("jsonrpc", "2.0")
            .put("method", method)
            .put("params", params ?: JSONObject.NULL)
        writeFrame(msg.toString())
    }

    private fun writeFrame(jsonPayload: String) {
        val bytes = LspClient.encodeFrame(jsonPayload)
        synchronized(writeLock) {
            outputStream.write(bytes)
            outputStream.flush()
        }
    }

    private fun handleIncomingFrame(jsonPayload: String) {
        val obj = runCatching { JSONObject(jsonPayload) }.getOrNull() ?: return
        if (obj.has("id") && !obj.isNull("id") && !obj.has("method")) {
            val id = obj.optInt("id", -1)
            pendingRequests.remove(id)?.complete(obj)
            return
        }
        val method = obj.optString("method", "")
        if (method == "textDocument/publishDiagnostics") {
            val params = obj.optJSONObject("params") ?: return
            val uri = params.optString("uri", "")
            val relPath = uri.substringAfterLast('/')
            val diagsArr = params.optJSONArray("diagnostics") ?: JSONArray()
            val mapped = (0 until diagsArr.length()).mapNotNull { idx ->
                val d = diagsArr.optJSONObject(idx) ?: return@mapNotNull null
                val start = d.optJSONObject("range")?.optJSONObject("start")
                val line = (start?.optInt("line", 0) ?: 0) + 1
                val col = (start?.optInt("character", 0) ?: 0) + 1
                val sev = when (d.optInt("severity", 2)) {
                    1 -> DiagnosticSeverity.ERROR
                    2 -> DiagnosticSeverity.WARNING
                    else -> DiagnosticSeverity.INFO
                }
                Diagnostic(
                    relativePath = relPath.ifBlank { uri },
                    line = line,
                    col = col,
                    severity = sev,
                    message = d.optString("message", "Diagnostic"),
                    code = d.opt("code")?.toString().orEmpty().ifBlank { "LSP" },
                )
            }
            diagnosticsListeners.forEach { runCatching { it(uri, mapped) } }
        }
    }

    private fun textDocPositionParams(uri: String, position: LspPosition): JSONObject =
        JSONObject()
            .put("textDocument", JSONObject().put("uri", uri))
            .put("position", JSONObject().put("line", position.line).put("character", position.character))

    private fun parseLocationsResponse(resp: JSONObject?): List<LspLocation> {
        val result = resp?.opt("result") ?: return emptyList()
        val items: List<JSONObject> = when (result) {
            is JSONObject -> listOf(result)
            is JSONArray -> (0 until result.length()).mapNotNull { result.optJSONObject(it) }
            else -> emptyList()
        }
        return items.mapNotNull { obj ->
            val uri = obj.optString("uri", obj.optString("targetUri", ""))
            if (uri.isEmpty()) return@mapNotNull null
            val start = obj.optJSONObject("range")?.optJSONObject("start")
                ?: obj.optJSONObject("targetRange")?.optJSONObject("start")
            LspLocation(uri, start?.optInt("line", 0) ?: 0, start?.optInt("character", 0) ?: 0)
        }
    }

    companion object {
        fun spawnProcess(command: List<String>, workingDir: java.io.File): LspSession {
            val proc = ProcessBuilder(command)
                .directory(workingDir)
                .redirectErrorStream(false)
                .start()
            return LspSession(proc.inputStream, proc.outputStream, command.firstOrNull().orEmpty())
        }
    }
}
