package com.example.data

import com.example.model.DebugFrame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class DapAdapterDescriptor(
    val debugType: String,
    val displayName: String,
    val binary: String,
    val installed: Boolean,
    val path: String = "",
)

sealed interface DapEvent {
    data class Stopped(val reason: String, val threadId: Int) : DapEvent
    data class Output(val category: String, val text: String) : DapEvent
    data class Terminated(val restart: Boolean) : DapEvent
    data class Exited(val exitCode: Int) : DapEvent
}

/**
 * Real Debug Adapter Protocol (DAP) async JSON-RPC/Content-Length transport over any
 * [InputStream]/[OutputStream] pair (external debug adapter subprocess or piped streams in tests).
 *
 * Honesty note: Probing never simulates a debug session. When no compatible DAP adapter binary
 * exists on the Android device, callers MUST report debugging as UNSUPPORTED.
 */
object DapAdapterRegistry {
    private val knownAdapters = listOf(
        Triple("python", "Python debugpy", "debugpy"),
        Triple("kotlin", "Kotlin Debug Adapter", "kotlin-debug-adapter"),
        Triple("node", "Node.js Debug Adapter", "js-debug-adapter"),
        Triple("lldb", "LLDB Debug Adapter", "lldb-vscode"),
        Triple("go", "Delve DAP", "dlv"),
    )

    fun probeAdapters(): List<DapAdapterDescriptor> = knownAdapters.map { (type, name, bin) ->
        val found = ToolchainManager.findBinary(bin)
        DapAdapterDescriptor(
            debugType = type,
            displayName = name,
            binary = bin,
            installed = found != null,
            path = found.orEmpty(),
        )
    }

    fun findAdapterForType(type: String): DapAdapterDescriptor? {
        val normalized = type.lowercase()
        val list = probeAdapters()
        return list.firstOrNull { it.installed && (it.debugType == normalized || it.binary == normalized) }
    }
}

class DapSession(
    private val inputStream: InputStream,
    private val outputStream: OutputStream,
    private val adapterLabel: String = "dap",
) : Closeable {

    private val nextSeq = AtomicInteger(1)
    private val running = AtomicBoolean(false)
    private val writeLock = Any()
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<JSONObject>>()
    private val eventListeners = CopyOnWriteArrayList<(DapEvent) -> Unit>()
    private var readerThread: Thread? = null

    fun addEventListener(listener: (DapEvent) -> Unit) {
        eventListeners.add(listener)
    }

    fun startReader() {
        if (!running.compareAndSet(false, true)) return
        readerThread = Thread({
            var carry = ByteArray(0)
            val buf = ByteArray(8192)
            try {
                while (running.get()) {
                    val n = inputStream.read(buf)
                    if (n < 0) break
                    val combined = ByteArrayOutputStream(carry.size + n).apply {
                        write(carry)
                        write(buf, 0, n)
                    }.toByteArray()
                    val (frames, remaining) = LspClient.decodeFrames(combined)
                    carry = remaining
                    frames.forEach { handleFrame(it) }
                }
            } catch (_: Exception) {
                // Closed
            } finally {
                running.set(false)
                val err = IllegalStateException("DAP session closed ($adapterLabel)")
                pending.values.forEach { it.completeExceptionally(err) }
                pending.clear()
            }
        }, "vscodroid-dap-reader-$adapterLabel").apply {
            isDaemon = true
            start()
        }
    }

    suspend fun initialize(timeoutMs: Long = 8_000L): Result<JSONObject> = runCatching {
        startReader()
        val args = JSONObject()
            .put("clientID", "vscodroid")
            .put("adapterID", adapterLabel)
            .put("linesStartAt1", true)
            .put("columnsStartAt1", true)
            .put("pathFormat", "path")
        sendRequest("initialize", args, timeoutMs)
    }

    suspend fun launch(program: String, args: List<String>, cwd: File, stopOnEntry: Boolean = false): Result<JSONObject> = runCatching {
        val params = JSONObject()
            .put("program", program)
            .put("args", JSONArray(args))
            .put("cwd", cwd.canonicalPath)
            .put("stopOnEntry", stopOnEntry)
        sendRequest("launch", params, 8_000L)
    }

    suspend fun setBreakpoints(filePath: String, lines: Set<Int>): Result<List<Int>> = runCatching {
        val bpArr = JSONArray()
        lines.sorted().forEach { bpArr.put(JSONObject().put("line", it)) }
        val params = JSONObject()
            .put("source", JSONObject().put("path", filePath))
            .put("breakpoints", bpArr)
        val resp = sendRequest("setBreakpoints", params, 5_000L)
        val verified = resp.optJSONObject("body")?.optJSONArray("breakpoints") ?: JSONArray()
        (0 until verified.length()).mapNotNull { idx ->
            verified.optJSONObject(idx)?.optInt("line")?.takeIf { it > 0 }
        }
    }

    suspend fun configurationDone(): Result<Unit> = runCatching {
        sendRequest("configurationDone", JSONObject(), 5_000L)
    }

    suspend fun stackTrace(threadId: Int = 1): List<DebugFrame> {
        val resp = runCatching {
            sendRequest("stackTrace", JSONObject().put("threadId", threadId), 5_000L)
        }.getOrNull() ?: return emptyList()
        val framesArr = resp.optJSONObject("body")?.optJSONArray("stackFrames") ?: JSONArray()
        return (0 until framesArr.length()).mapNotNull { idx ->
            val f = framesArr.optJSONObject(idx) ?: return@mapNotNull null
            DebugFrame(
                functionName = f.optString("name", "<frame>"),
                file = f.optJSONObject("source")?.optString("path", "").orEmpty(),
                line = f.optInt("line", 1),
                locals = emptyMap(),
            )
        }
    }

    suspend fun next(threadId: Int = 1): Result<Unit> = runCatching {
        sendRequest("next", JSONObject().put("threadId", threadId), 5_000L)
    }

    suspend fun continueExecution(threadId: Int = 1): Result<Unit> = runCatching {
        sendRequest("continue", JSONObject().put("threadId", threadId), 5_000L)
    }

    suspend fun disconnect() {
        if (running.get()) {
            runCatching { sendRequest("disconnect", JSONObject().put("terminateDebuggee", true), 3_000L) }
        }
        close()
    }

    override fun close() {
        running.set(false)
        runCatching { outputStream.close() }
        runCatching { inputStream.close() }
        readerThread?.interrupt()
    }

    suspend fun sendRequest(command: String, arguments: JSONObject, timeoutMs: Long = 6_000L): JSONObject {
        val seq = nextSeq.getAndIncrement()
        val deferred = CompletableDeferred<JSONObject>()
        pending[seq] = deferred
        val msg = JSONObject()
            .put("seq", seq)
            .put("type", "request")
            .put("command", command)
            .put("arguments", arguments)
        val bytes = LspClient.encodeFrame(msg.toString())
        synchronized(writeLock) {
            outputStream.write(bytes)
            outputStream.flush()
        }
        return try {
            withTimeout(timeoutMs) {
                val resp = deferred.await()
                if (!resp.optBoolean("success", true)) {
                    error("DAP '$command' failed: ${resp.optString("message", "unknown error")}")
                }
                resp
            }
        } finally {
            pending.remove(seq)
        }
    }

    private fun handleFrame(raw: String) {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "response" -> {
                val reqSeq = obj.optInt("request_seq", -1)
                pending.remove(reqSeq)?.complete(obj)
            }
            "event" -> {
                val body = obj.optJSONObject("body") ?: JSONObject()
                val evt = when (obj.optString("event")) {
                    "stopped" -> DapEvent.Stopped(body.optString("reason", "breakpoint"), body.optInt("threadId", 1))
                    "output" -> DapEvent.Output(body.optString("category", "console"), SecurityGuards.redactSecrets(body.optString("output", "")))
                    "terminated" -> DapEvent.Terminated(body.optBoolean("restart", false))
                    "exited" -> DapEvent.Exited(body.optInt("exitCode", 0))
                    else -> null
                }
                evt?.let { e -> eventListeners.forEach { runCatching { it(e) } } }
            }
        }
    }
}
