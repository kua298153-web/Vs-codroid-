package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class NotebookCellType(val jsonName: String, val badge: String) {
    CODE("code", "CODE"),
    MARKDOWN("markdown", "MD"),
    RAW("raw", "RAW");

    companion object {
        fun fromJson(raw: String?): NotebookCellType = when (raw?.lowercase()) {
            "markdown" -> MARKDOWN
            "raw" -> RAW
            else -> CODE
        }
    }
}

data class NotebookOutputItem(
    val outputType: String, // "stream" | "execute_result" | "display_data" | "error"
    val text: String = "",
    val streamName: String = "stdout",
    val htmlPresent: Boolean = false,
    val svgPresent: Boolean = false,
    val imagePngBase64: String? = null,
    val imageJpegBase64: String? = null,
    val errorName: String? = null,
    val errorValue: String? = null,
    val rawJson: String,
)

data class NotebookCell(
    val id: String,
    val type: NotebookCellType,
    val source: String,
    val executionCount: Int? = null,
    val outputs: List<NotebookOutputItem> = emptyList(),
    val metadataJson: String = "{}",
    val attachmentsJson: String? = null,
    val extraFieldsJson: String = "{}",
)

data class JupyterNotebook(
    val nbformat: Int = 4,
    val nbformatMinor: Int = 5,
    val metadataJson: String = "{}",
    val cells: List<NotebookCell> = emptyList(),
    val extraTopLevelJson: String = "{}",
) {
    val kernelDisplayName: String
        get() = runCatching {
            JSONObject(metadataJson)
                .optJSONObject("kernelspec")
                ?.optString("display_name", "")
                ?.takeIf { it.isNotBlank() }
                ?: JSONObject(metadataJson)
                    .optJSONObject("language_info")
                    ?.optString("name", "python3")
                ?: "python3"
        }.getOrDefault("python3")
}

data class NotebookCellDiff(
    val cellIndex: Int,
    val cellId: String,
    val status: String, // "UNCHANGED" | "MODIFIED" | "ADDED" | "REMOVED"
    val summary: String,
)

/**
 * Lossless nbformat v4.5+ Jupyter notebook engine.
 * Preserves unknown top-level fields, cell IDs, metadata, outputs, execution counts,
 * attachments, and unknown per-cell fields across round-trip save/load cycles.
 */
object NotebookEngine {

    private val validCellIdRegex = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val knownTopLevelKeys = setOf("nbformat", "nbformat_minor", "metadata", "cells")
    private val knownCellKeys = setOf("id", "cell_type", "source", "metadata", "execution_count", "outputs", "attachments")

    fun newCellId(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    fun sanitizeCellId(raw: String?): String {
        val candidate = raw?.trim().orEmpty()
        if (validCellIdRegex.matches(candidate)) return candidate
        val cleaned = candidate.replace(Regex("[^A-Za-z0-9_-]"), "").take(64)
        return cleaned.ifBlank { newCellId() }
    }

    fun parse(jsonText: String): Result<JupyterNotebook> = runCatching {
        val root = JSONObject(jsonText)
        val nbformat = root.optInt("nbformat", 4)
        val nbformatMinor = root.optInt("nbformat_minor", 5)
        val metadataObj = root.optJSONObject("metadata") ?: JSONObject()

        val extraTop = JSONObject()
        val topKeys = root.keys()
        while (topKeys.hasNext()) {
            val k = topKeys.next()
            if (k !in knownTopLevelKeys) {
                extraTop.put(k, root.get(k))
            }
        }

        val cellsArr = root.optJSONArray("cells") ?: JSONArray()
        val cells = (0 until cellsArr.length()).map { idx ->
            val obj = cellsArr.getJSONObject(idx)
            val id = sanitizeCellId(obj.optString("id", ""))
            val type = NotebookCellType.fromJson(obj.optString("cell_type", "code"))
            val source = readSourceField(obj.opt("source"))
            val metaStr = (obj.optJSONObject("metadata") ?: JSONObject()).toString()
            val execCount = if (type == NotebookCellType.CODE && obj.has("execution_count") && !obj.isNull("execution_count")) {
                obj.optInt("execution_count")
            } else null

            val outputs = if (type == NotebookCellType.CODE && obj.has("outputs")) {
                parseOutputs(obj.optJSONArray("outputs") ?: JSONArray())
            } else emptyList()

            val attachmentsJson = if (obj.has("attachments") && !obj.isNull("attachments")) {
                obj.optJSONObject("attachments")?.toString()
            } else null

            val extraCell = JSONObject()
            val cKeys = obj.keys()
            while (cKeys.hasNext()) {
                val ck = cKeys.next()
                if (ck !in knownCellKeys) {
                    extraCell.put(ck, obj.get(ck))
                }
            }

            NotebookCell(
                id = id,
                type = type,
                source = source,
                executionCount = execCount,
                outputs = outputs,
                metadataJson = metaStr,
                attachmentsJson = attachmentsJson,
                extraFieldsJson = extraCell.toString(),
            )
        }

        JupyterNotebook(
            nbformat = nbformat,
            nbformatMinor = nbformatMinor,
            metadataJson = metadataObj.toString(),
            cells = cells,
            extraTopLevelJson = extraTop.toString(),
        )
    }

    fun serialize(notebook: JupyterNotebook, indent: Int = 2): String {
        val root = JSONObject()
        val extraTop = runCatching { JSONObject(notebook.extraTopLevelJson) }.getOrDefault(JSONObject())
        val eKeys = extraTop.keys()
        while (eKeys.hasNext()) {
            val k = eKeys.next()
            root.put(k, extraTop.get(k))
        }

        val cellsArr = JSONArray()
        notebook.cells.forEach { cell ->
            val obj = JSONObject()
            val extraCell = runCatching { JSONObject(cell.extraFieldsJson) }.getOrDefault(JSONObject())
            val ck = extraCell.keys()
            while (ck.hasNext()) {
                val key = ck.next()
                obj.put(key, extraCell.get(key))
            }
            obj.put("cell_type", cell.type.jsonName)
            obj.put("id", sanitizeCellId(cell.id))
            obj.put("metadata", runCatching { JSONObject(cell.metadataJson) }.getOrDefault(JSONObject()))
            obj.put("source", writeSourceField(cell.source))
            if (cell.attachmentsJson != null) {
                runCatching { JSONObject(cell.attachmentsJson) }.onSuccess {
                    obj.put("attachments", it)
                }
            }
            if (cell.type == NotebookCellType.CODE) {
                obj.put("execution_count", cell.executionCount ?: JSONObject.NULL)
                val outArr = JSONArray()
                cell.outputs.forEach { item ->
                    runCatching { JSONObject(item.rawJson) }.onSuccess { outArr.put(it) }
                }
                obj.put("outputs", outArr)
            }
            cellsArr.put(obj)
        }

        root.put("cells", cellsArr)
        root.put("metadata", runCatching { JSONObject(notebook.metadataJson) }.getOrDefault(JSONObject()))
        root.put("nbformat", notebook.nbformat)
        root.put("nbformat_minor", notebook.nbformatMinor)
        return root.toString(indent)
    }

    private fun readSourceField(raw: Any?): String = when (raw) {
        is JSONArray -> buildString {
            for (i in 0 until raw.length()) {
                append(raw.optString(i, ""))
            }
        }
        is String -> raw
        else -> ""
    }

    private fun writeSourceField(source: String): JSONArray {
        val arr = JSONArray()
        if (source.isEmpty()) return arr
        val parts = source.split('\n')
        parts.forEachIndexed { idx, line ->
            if (idx < parts.lastIndex) arr.put("$line\n") else if (line.isNotEmpty()) arr.put(line)
        }
        return arr
    }

    private fun parseOutputs(arr: JSONArray): List<NotebookOutputItem> {
        val list = mutableListOf<NotebookOutputItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val type = obj.optString("output_type", "stream")
            val rawJson = obj.toString()
            when (type) {
                "stream" -> {
                    list.add(
                        NotebookOutputItem(
                            outputType = type,
                            streamName = obj.optString("name", "stdout"),
                            text = readSourceField(obj.opt("text")),
                            rawJson = rawJson,
                        )
                    )
                }
                "error" -> {
                    val ename = obj.optString("ename", "Error")
                    val evalue = obj.optString("evalue", "")
                    val tb = obj.optJSONArray("traceback")?.let { t ->
                        (0 until t.length()).joinToString("\n") { t.optString(it) }
                    }.orEmpty()
                    list.add(
                        NotebookOutputItem(
                            outputType = type,
                            errorName = ename,
                            errorValue = evalue,
                            text = if (tb.isNotBlank()) tb else "$ename: $evalue",
                            rawJson = rawJson,
                        )
                    )
                }
                "execute_result", "display_data" -> {
                    val data = obj.optJSONObject("data") ?: JSONObject()
                    val plain = readSourceField(data.opt("text/plain"))
                    val hasHtml = data.has("text/html")
                    val hasSvg = data.has("image/svg+xml")
                    val png = data.optString("image/png", "").takeIf { it.isNotBlank() }
                    val jpg = data.optString("image/jpeg", "").takeIf { it.isNotBlank() }
                    list.add(
                        NotebookOutputItem(
                            outputType = type,
                            text = plain,
                            htmlPresent = hasHtml,
                            svgPresent = hasSvg,
                            imagePngBase64 = png,
                            imageJpegBase64 = jpg,
                            rawJson = rawJson,
                        )
                    )
                }
                else -> {
                    list.add(NotebookOutputItem(outputType = type, text = "[output_type: $type]", rawJson = rawJson))
                }
            }
        }
        return list
    }

    fun addCell(nb: JupyterNotebook, type: NotebookCellType, source: String = "", afterIndex: Int? = null): JupyterNotebook {
        val cell = NotebookCell(id = newCellId(), type = type, source = source)
        val mutable = nb.cells.toMutableList()
        val insertAt = if (afterIndex != null) (afterIndex + 1).coerceIn(0, mutable.size) else mutable.size
        mutable.add(insertAt, cell)
        return nb.copy(cells = mutable)
    }

    fun updateCellSource(nb: JupyterNotebook, cellId: String, source: String): JupyterNotebook =
        nb.copy(cells = nb.cells.map { if (it.id == cellId) it.copy(source = source) else it })

    fun deleteCell(nb: JupyterNotebook, cellId: String): JupyterNotebook =
        nb.copy(cells = nb.cells.filterNot { it.id == cellId })

    fun duplicateCell(nb: JupyterNotebook, cellId: String): JupyterNotebook {
        val idx = nb.cells.indexOfFirst { it.id == cellId }
        if (idx < 0) return nb
        val copy = nb.cells[idx].copy(id = newCellId(), executionCount = null)
        val mutable = nb.cells.toMutableList()
        mutable.add(idx + 1, copy)
        return nb.copy(cells = mutable)
    }

    fun moveCell(nb: JupyterNotebook, cellId: String, delta: Int): JupyterNotebook {
        val idx = nb.cells.indexOfFirst { it.id == cellId }
        val target = idx + delta
        if (idx < 0 || target !in nb.cells.indices) return nb
        val mutable = nb.cells.toMutableList()
        val item = mutable.removeAt(idx)
        mutable.add(target, item)
        return nb.copy(cells = mutable)
    }

    fun changeCellType(nb: JupyterNotebook, cellId: String, type: NotebookCellType): JupyterNotebook =
        nb.copy(
            cells = nb.cells.map { cell ->
                if (cell.id != cellId) cell
                else cell.copy(
                    type = type,
                    executionCount = if (type == NotebookCellType.CODE) cell.executionCount else null,
                    outputs = if (type == NotebookCellType.CODE) cell.outputs else emptyList(),
                )
            }
        )

    fun clearOutputs(nb: JupyterNotebook, cellId: String? = null): JupyterNotebook =
        nb.copy(
            cells = nb.cells.map { cell ->
                if (cellId == null || cell.id == cellId) cell.copy(outputs = emptyList(), executionCount = null) else cell
            }
        )

    fun fromPythonScript(script: String): JupyterNotebook {
        val normalized = script.replace("\r\n", "\n")
        val marker = Regex("(?m)^#\\s*%%.*$")
        val segments = marker.split(normalized).map { it.trim('\n') }.filter { it.isNotBlank() }
        val cells = if (segments.isEmpty()) {
            listOf(NotebookCell(id = newCellId(), type = NotebookCellType.CODE, source = normalized))
        } else {
            segments.map { NotebookCell(id = newCellId(), type = NotebookCellType.CODE, source = it) }
        }
        return createDefaultNotebook(cells)
    }

    fun toPythonScript(nb: JupyterNotebook): String = buildString {
        appendLine("# Exported from VSCodroid Notebook (${nb.cells.size} cells)")
        nb.cells.forEach { cell ->
            appendLine()
            when (cell.type) {
                NotebookCellType.CODE -> {
                    appendLine("# %%")
                    appendLine(cell.source)
                }
                NotebookCellType.MARKDOWN -> {
                    appendLine("# %% [markdown]")
                    cell.source.split('\n').forEach { appendLine("# $it") }
                }
                NotebookCellType.RAW -> {
                    appendLine("# %% [raw]")
                    cell.source.split('\n').forEach { appendLine("# $it") }
                }
            }
        }
    }.trimEnd() + "\n"

    fun createDefaultNotebook(cells: List<NotebookCell> = emptyList()): JupyterNotebook {
        val metadata = JSONObject()
            .put(
                "kernelspec",
                JSONObject()
                    .put("display_name", "Python 3")
                    .put("language", "python")
                    .put("name", "python3"),
            )
            .put(
                "language_info",
                JSONObject()
                    .put("name", "python")
                    .put("version", "3.11"),
            )
        return JupyterNotebook(
            nbformat = 4,
            nbformatMinor = 5,
            metadataJson = metadata.toString(),
            cells = cells.ifEmpty {
                listOf(
                    NotebookCell(
                        id = newCellId(),
                        type = NotebookCellType.MARKDOWN,
                        source = "# VSCodroid Notebook\n\nEdit cells natively offline, or open in Google Colab for cloud GPU/CPU execution.",
                    ),
                    NotebookCell(
                        id = newCellId(),
                        type = NotebookCellType.CODE,
                        source = "import sys\nprint('Python version:', sys.version)\n",
                    ),
                )
            },
        )
    }

    fun createMlStarterNotebook(): JupyterNotebook {
        val cells = listOf(
            NotebookCell(
                id = newCellId(),
                type = NotebookCellType.MARKDOWN,
                source = "# ML Experiment Starter\n\nUses standard scientific Python libraries when executed on Colab or a local Python environment with dependencies installed.",
            ),
            NotebookCell(
                id = newCellId(),
                type = NotebookCellType.CODE,
                source = "import numpy as np\nimport pandas as pd\nfrom sklearn.model_selection import train_test_split\nfrom sklearn.linear_model import LogisticRegression\n\nprint('Ready for dataset loading')",
            ),
            NotebookCell(
                id = newCellId(),
                type = NotebookCellType.CODE,
                source = "# Replace with your CSV path\n# df = pd.read_csv('data.csv')\n# print(df.describe())\nX = np.random.randn(200, 4)\ny = (X[:, 0] + X[:, 1] > 0).astype(int)\nX_train, X_test, y_train, y_test = train_test_split(X, y, test_size=0.2, random_state=42)\nmodel = LogisticRegression().fit(X_train, y_train)\nprint('Validation accuracy:', round(model.score(X_test, y_test), 4))",
            ),
        )
        return createDefaultNotebook(cells)
    }

    fun diffNotebooks(base: JupyterNotebook, current: JupyterNotebook): List<NotebookCellDiff> {
        val baseById = base.cells.associateBy { it.id }
        val currentIds = current.cells.map { it.id }.toSet()
        val diffs = mutableListOf<NotebookCellDiff>()

        current.cells.forEachIndexed { idx, cell ->
            val old = baseById[cell.id]
            when {
                old == null -> diffs.add(NotebookCellDiff(idx, cell.id, "ADDED", "New ${cell.type.jsonName} cell"))
                old.type != cell.type -> diffs.add(NotebookCellDiff(idx, cell.id, "MODIFIED", "Type ${old.type.jsonName} → ${cell.type.jsonName}"))
                old.source != cell.source -> diffs.add(NotebookCellDiff(idx, cell.id, "MODIFIED", "Source updated (${cell.source.length} chars)"))
                old.outputs.size != cell.outputs.size -> diffs.add(NotebookCellDiff(idx, cell.id, "MODIFIED", "Outputs ${old.outputs.size} → ${cell.outputs.size}"))
                else -> diffs.add(NotebookCellDiff(idx, cell.id, "UNCHANGED", "Unchanged"))
            }
        }
        base.cells.forEachIndexed { idx, old ->
            if (old.id !in currentIds) {
                diffs.add(NotebookCellDiff(idx, old.id, "REMOVED", "Deleted ${old.type.jsonName} cell"))
            }
        }
        return diffs
    }

    /**
     * Honestly probes for a real local Python 3 interpreter on the Android device.
     * Never simulates kernel execution when Python is unavailable.
     */
    fun executeCodeCellLocally(
        cell: NotebookCell,
        nextExecCount: Int,
        workingDir: File,
    ): NotebookCell {
        val pythonBin = ToolchainManager.findBinary("python3")
        if (pythonBin == null) {
            val notice = JSONObject()
                .put("output_type", "stream")
                .put("name", "stderr")
                .put(
                    "text",
                    JSONArray().put(
                        "[Local Kernel Unavailable] No 'python3' binary was detected on this Android device.\n" +
                            "Cell source was preserved without simulated output.\n" +
                            "Use 'Open Colab' to run on a Google Colab cloud runtime, or install Python in Termux.\n",
                    ),
                )
            return cell.copy(
                outputs = listOf(
                    NotebookOutputItem(
                        outputType = "stream",
                        streamName = "stderr",
                        text = "[Local Kernel Unavailable] No 'python3' binary was detected on this Android device.\n" +
                            "Cell source was preserved without simulated output.\n" +
                            "Use 'Open Colab' to run on a Google Colab cloud runtime, or install Python in Termux.",
                        rawJson = notice.toString(),
                    )
                )
            )
        }

        return runCatching {
            val pb = ProcessBuilder(pythonBin, "-c", cell.source)
                .directory(workingDir)
                .redirectErrorStream(false)
            val proc = pb.start()
            val outBuf = StringBuilder()
            val errBuf = StringBuilder()
            val tOut = Thread {
                runCatching { proc.inputStream.bufferedReader().use { outBuf.append(it.readText().take(32_768)) } }
            }
            val tErr = Thread {
                runCatching { proc.errorStream.bufferedReader().use { errBuf.append(it.readText().take(16_384)) } }
            }
            tOut.start()
            tErr.start()
            val finished = ProcessCompat.waitFor(proc, 15, TimeUnit.SECONDS)
            if (!finished) {
                ProcessCompat.destroyForcibly(proc)
                val rawErr = JSONObject().put("output_type", "stream").put("name", "stderr")
                    .put("text", JSONArray().put("Execution timed out after 15s.\n"))
                return@runCatching cell.copy(
                    executionCount = nextExecCount,
                    outputs = listOf(NotebookOutputItem("stream", "Execution timed out after 15s.", "stderr", rawJson = rawErr.toString())),
                )
            }
            tOut.join(1000)
            tErr.join(1000)

            val outs = mutableListOf<NotebookOutputItem>()
            val cleanOut = SecurityGuards.redactSecrets(outBuf.toString())
            val cleanErr = SecurityGuards.redactSecrets(errBuf.toString())
            if (cleanOut.isNotEmpty()) {
                val j = JSONObject().put("output_type", "stream").put("name", "stdout").put("text", writeSourceField(cleanOut))
                outs.add(NotebookOutputItem("stream", cleanOut, "stdout", rawJson = j.toString()))
            }
            if (cleanErr.isNotEmpty()) {
                val j = JSONObject().put("output_type", "stream").put("name", "stderr").put("text", writeSourceField(cleanErr))
                outs.add(NotebookOutputItem("stream", cleanErr, "stderr", rawJson = j.toString()))
            }
            cell.copy(executionCount = nextExecCount, outputs = outs)
        }.getOrElse { err ->
            val msg = "Kernel launch error: ${err.message ?: "unknown"}"
            val j = JSONObject().put("output_type", "stream").put("name", "stderr").put("text", JSONArray().put(msg))
            cell.copy(outputs = listOf(NotebookOutputItem("stream", msg, "stderr", rawJson = j.toString())))
        }
    }
}
