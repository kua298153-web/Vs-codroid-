package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class KernelExecutionResult(
    val executionCount: Int,
    val outputs: List<NotebookOutputItem>,
    val ok: Boolean,
    val kernelBackend: String,
)

/**
 * Gate C (Local) — Persistent local Python 3 kernel communicating via JSON-lines over stdin/stdout.
 * Maintains a single shared `globals()` dictionary across cell executions so variables, imports,
 * and functions defined in cell 1 remain alive in cell 2+.
 *
 * Honesty note: Requires a real `python3` binary executable on the device/host.
 * Never fakes execution when Python is absent.
 */
class LocalPersistentPythonKernel {

    @Volatile
    private var process: Process? = null
    @Volatile
    private var writer: BufferedWriter? = null
    @Volatile
    private var reader: BufferedReader? = null
    private val execCounter = AtomicInteger(0)
    private val lock = Any()

    val isRunning: Boolean
        get() = ProcessCompat.isAlive(process)

    fun start(workingDir: File): Result<Unit> = synchronized(lock) {
        runCatching {
            if (isRunning) return@runCatching
            val pythonBin = ToolchainManager.findBinary("python3")
                ?: error("No executable 'python3' binary found on this device.")
            val workerScript = """
                import sys, json, io, traceback, contextlib
                _ns = {"__name__": "__main__"}
                for _line in sys.stdin:
                    _line = _line.strip()
                    if not _line:
                        continue
                    try:
                        _req = json.loads(_line)
                    except Exception as _e:
                        print(json.dumps({"ok": False, "stdout": "", "stderr": str(_e), "ename": "JSONDecodeError", "evalue": str(_e), "traceback": []}), flush=True)
                        continue
                    if _req.get("op") == "shutdown":
                        print(json.dumps({"ok": True, "shutdown": True}), flush=True)
                        break
                    if _req.get("op") == "reset":
                        _ns = {"__name__": "__main__"}
                        print(json.dumps({"ok": True, "reset": True}), flush=True)
                        continue
                    _code = _req.get("code", "")
                    _out = io.StringIO()
                    _err = io.StringIO()
                    _resp = {"ok": True, "stdout": "", "stderr": ""}
                    try:
                        with contextlib.redirect_stdout(_out), contextlib.redirect_stderr(_err):
                            exec(compile(_code, "<cell>", "exec"), _ns)
                    except BaseException as _ex:
                        _resp["ok"] = False
                        _resp["ename"] = type(_ex).__name__
                        _resp["evalue"] = str(_ex)
                        _resp["traceback"] = traceback.format_exc().splitlines()
                    _resp["stdout"] = _out.getvalue()
                    _resp["stderr"] = _err.getvalue()
                    print(json.dumps(_resp), flush=True)
            """.trimIndent()

            val pb = ProcessBuilder(pythonBin, "-u", "-c", workerScript)
                .directory(if (workingDir.isDirectory) workingDir else File("."))
                .redirectErrorStream(false)
            val proc = pb.start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream, StandardCharsets.UTF_8))
            reader = BufferedReader(InputStreamReader(proc.inputStream, StandardCharsets.UTF_8))
            execCounter.set(0)
        }
    }

    fun execute(code: String, workingDir: File, timeoutMs: Long = 15_000L): KernelExecutionResult = synchronized(lock) {
        if (!isRunning) {
            val started = start(workingDir)
            if (started.isFailure) {
                val msg = started.exceptionOrNull()?.message ?: "Python 3 kernel unavailable"
                val raw = JSONObject().put("output_type", "stream").put("name", "stderr")
                    .put("text", JSONArray().put("[Local Kernel Unavailable] $msg\n"))
                return KernelExecutionResult(
                    executionCount = execCounter.get(),
                    outputs = listOf(NotebookOutputItem("stream", msg, "stderr", rawJson = raw.toString())),
                    ok = false,
                    kernelBackend = "unavailable",
                )
            }
        }

        val count = execCounter.incrementAndGet()
        return runCatching {
            val req = JSONObject().put("op", "execute").put("code", code)
            val w = writer ?: error("Kernel stdin closed")
            w.write(req.toString())
            w.newLine()
            w.flush()

            val r = reader ?: error("Kernel stdout closed")
            var responseLine: String? = null
            val readThread = Thread {
                responseLine = runCatching { r.readLine() }.getOrNull()
            }.apply { isDaemon = true; start() }
            readThread.join(timeoutMs)

            if (readThread.isAlive || responseLine == null) {
                restart(workingDir)
                val errText = if (readThread.isAlive) "Execution timed out after ${timeoutMs / 1000}s; kernel restarted." else "Kernel terminated unexpectedly."
                val raw = JSONObject().put("output_type", "error")
                    .put("ename", "KernelTimeout")
                    .put("evalue", errText)
                    .put("traceback", JSONArray().put(errText))
                return@runCatching KernelExecutionResult(
                    executionCount = count,
                    outputs = listOf(NotebookOutputItem("error", errText, errorName = "KernelTimeout", errorValue = errText, rawJson = raw.toString())),
                    ok = false,
                    kernelBackend = "local-persistent-python3",
                )
            }

            val obj = JSONObject(responseLine!!)
            val outs = mutableListOf<NotebookOutputItem>()
            val stdout = SecurityGuards.redactSecrets(obj.optString("stdout", ""))
            val stderr = SecurityGuards.redactSecrets(obj.optString("stderr", ""))
            if (stdout.isNotEmpty()) {
                val j = JSONObject().put("output_type", "stream").put("name", "stdout").put("text", stdout)
                outs.add(NotebookOutputItem("stream", stdout, "stdout", rawJson = j.toString()))
            }
            if (stderr.isNotEmpty()) {
                val j = JSONObject().put("output_type", "stream").put("name", "stderr").put("text", stderr)
                outs.add(NotebookOutputItem("stream", stderr, "stderr", rawJson = j.toString()))
            }
            val ok = obj.optBoolean("ok", true)
            if (!ok) {
                val ename = obj.optString("ename", "Error")
                val evalue = SecurityGuards.redactSecrets(obj.optString("evalue", ""))
                val tbArr = obj.optJSONArray("traceback") ?: JSONArray()
                val tbText = (0 until tbArr.length()).joinToString("\n") { SecurityGuards.redactSecrets(tbArr.optString(it)) }
                val j = JSONObject().put("output_type", "error")
                    .put("ename", ename)
                    .put("evalue", evalue)
                    .put("traceback", tbArr)
                outs.add(
                    NotebookOutputItem(
                        outputType = "error",
                        text = tbText.ifBlank { "$ename: $evalue" },
                        errorName = ename,
                        errorValue = evalue,
                        rawJson = j.toString(),
                    )
                )
            }
            KernelExecutionResult(
                executionCount = count,
                outputs = outs,
                ok = ok,
                kernelBackend = "local-persistent-python3",
            )
        }.getOrElse { err ->
            val msg = err.message ?: "Kernel I/O error"
            val raw = JSONObject().put("output_type", "stream").put("name", "stderr").put("text", msg)
            KernelExecutionResult(count, listOf(NotebookOutputItem("stream", msg, "stderr", rawJson = raw.toString())), false, "local-persistent-python3")
        }
    }

    fun resetNamespace(workingDir: File): Boolean = synchronized(lock) {
        if (!isRunning) return@synchronized false
        return@synchronized runCatching {
            val w = writer ?: return@runCatching false
            w.write(JSONObject().put("op", "reset").toString())
            w.newLine()
            w.flush()
            val ack = reader?.readLine() ?: return@runCatching false
            execCounter.set(0)
            JSONObject(ack).optBoolean("ok", false)
        }.getOrDefault(false)
    }

    fun restart(workingDir: File): Result<Unit> = synchronized(lock) {
        stop()
        start(workingDir)
    }

    fun stop() = synchronized(lock) {
        val proc = process ?: return@synchronized
        runCatching {
            writer?.write(JSONObject().put("op", "shutdown").toString())
            writer?.newLine()
            writer?.flush()
            writer?.close()
        }
        runCatching { reader?.close() }
        writer = null
        reader = null
        if (!runCatching { ProcessCompat.waitFor(proc, 500, TimeUnit.MILLISECONDS) }.getOrDefault(false)) {
            runCatching { ProcessCompat.destroyForcibly(proc) }
        }
        process = null
    }
}
