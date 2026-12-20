package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class ColumnProfile(
    val name: String,
    val inferredType: String, // "int" | "float" | "boolean" | "string" | "empty"
    val totalCount: Int,
    val missingCount: Int,
    val distinctCount: Int,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val meanValue: Double? = null,
    val sample: String = "",
)

data class DatasetPreview(
    val format: String, // "CSV" | "TSV" | "JSON" | "JSONL"
    val columns: List<String>,
    val rows: List<List<String>>,
    val totalRowsScanned: Int,
    val truncated: Boolean,
    val profiles: List<ColumnProfile>,
)

data class PythonDependency(
    val raw: String,
    val name: String,
    val constraint: String,
    val sourceFile: String,
)

/**
 * Bounded, memory-safe dataset explorer and column profiler for CSV, TSV, JSON, and JSONL.
 */
object DatasetEngine {

    const val DEFAULT_MAX_ROWS = 250

    fun parseCsvOrTsv(content: String, delimiter: Char, maxRows: Int = DEFAULT_MAX_ROWS): DatasetPreview =
        parseCsvOrTsvReader(content.reader(), delimiter, maxRows)

    fun parseCsvOrTsvFromFile(file: File, delimiter: Char, maxRows: Int = DEFAULT_MAX_ROWS): DatasetPreview {
        if (!file.isFile) {
            return DatasetPreview(if (delimiter == '\t') "TSV" else "CSV", emptyList(), emptyList(), 0, false, emptyList())
        }
        return file.bufferedReader(Charsets.UTF_8).use { reader ->
            parseCsvOrTsvReader(reader, delimiter, maxRows)
        }
    }

    /**
     * Streaming RFC-4180 compliant CSV/TSV parser supporting quoted multiline fields,
     * escaped double-quotes (""), CRLF/CR/LF line endings, and bounded row/field memory caps.
     */
    fun parseCsvOrTsvReader(
        reader: java.io.Reader,
        delimiter: Char,
        maxRows: Int = DEFAULT_MAX_ROWS,
        maxFieldChars: Int = 16_384,
    ): DatasetPreview {
        val format = if (delimiter == '\t') "TSV" else "CSV"
        val headers = mutableListOf<String>()
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var headerParsed = false
        var truncated = false
        var chInt = reader.read()
        var pendingChar: Int? = null

        fun nextChar(): Int {
            val p = pendingChar
            if (p != null) {
                pendingChar = null
                return p
            }
            return reader.read()
        }

        fun commitField() {
            currentRow.add(field.toString())
            field.clear()
        }

        fun commitRow() {
            if (currentRow.size == 1 && currentRow[0].isEmpty() && headerParsed) {
                currentRow.clear()
                return
            }
            if (!headerParsed) {
                headers.addAll(currentRow)
                headerParsed = true
            } else if (rows.size < maxRows) {
                rows.add(List(headers.size) { idx -> currentRow.getOrElse(idx) { "" } })
            } else {
                truncated = true
            }
            currentRow.clear()
        }

        while (chInt != -1 && !truncated) {
            val ch = chInt.toChar()
            when {
                inQuotes -> {
                    if (ch == '"') {
                        val lookahead = nextChar()
                        if (lookahead == '"'.code) {
                            if (field.length < maxFieldChars) field.append('"')
                        } else {
                            inQuotes = false
                            if (lookahead != -1) pendingChar = lookahead
                        }
                    } else {
                        if (field.length < maxFieldChars) field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> commitField()
                ch == '\r' -> {
                    val lookahead = nextChar()
                    if (lookahead != '\n'.code && lookahead != -1) pendingChar = lookahead
                    commitField()
                    commitRow()
                }
                ch == '\n' -> {
                    commitField()
                    commitRow()
                }
                else -> if (field.length < maxFieldChars) field.append(ch)
            }
            chInt = nextChar()
        }
        if (!truncated && (field.isNotEmpty() || currentRow.isNotEmpty())) {
            commitField()
            commitRow()
        }

        if (headers.isEmpty()) {
            return DatasetPreview(format, emptyList(), emptyList(), 0, false, emptyList())
        }
        return DatasetPreview(
            format = format,
            columns = headers,
            rows = rows,
            totalRowsScanned = rows.size,
            truncated = truncated,
            profiles = profileColumns(headers, rows),
        )
    }

    fun parseJsonl(content: String, maxRows: Int = DEFAULT_MAX_ROWS): DatasetPreview {
        val lines = content.replace("\r\n", "\n").split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        val truncated = lines.size > maxRows
        val objects = lines.take(maxRows).mapNotNull { runCatching { JSONObject(it) }.getOrNull() }
        return buildFromJsonObjects("JSONL", objects, truncated)
    }

    fun parseJsonArray(content: String, maxRows: Int = DEFAULT_MAX_ROWS): DatasetPreview {
        val arr = runCatching { JSONArray(content.trim()) }.getOrElse {
            return DatasetPreview("JSON", emptyList(), emptyList(), 0, false, emptyList())
        }
        val truncated = arr.length() > maxRows
        val objects = (0 until minOf(arr.length(), maxRows)).mapNotNull { arr.optJSONObject(it) }
        return buildFromJsonObjects("JSON", objects, truncated)
    }

    fun parseAuto(fileName: String, content: String, maxRows: Int = DEFAULT_MAX_ROWS): DatasetPreview {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "tsv" -> parseCsvOrTsv(content, '\t', maxRows)
            "jsonl" -> parseJsonl(content, maxRows)
            "json" -> parseJsonArray(content, maxRows)
            else -> parseCsvOrTsv(content, ',', maxRows)
        }
    }

    private fun buildFromJsonObjects(format: String, objects: List<JSONObject>, truncated: Boolean): DatasetPreview {
        if (objects.isEmpty()) return DatasetPreview(format, emptyList(), emptyList(), 0, truncated, emptyList())
        val colSet = linkedSetOf<String>()
        objects.forEach { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) colSet.add(keys.next())
        }
        val cols = colSet.toList()
        val rows = objects.map { obj ->
            cols.map { k ->
                if (!obj.has(k) || obj.isNull(k)) "" else obj.opt(k)?.toString().orEmpty()
            }
        }
        return DatasetPreview(format, cols, rows, rows.size, truncated, profileColumns(cols, rows))
    }

    fun filterAndSort(
        preview: DatasetPreview,
        query: String,
        sortColumnIndex: Int?,
        ascending: Boolean,
    ): List<List<String>> {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) {
            preview.rows
        } else {
            preview.rows.filter { row -> row.any { it.lowercase().contains(q) } }
        }
        if (sortColumnIndex == null || sortColumnIndex !in preview.columns.indices) return filtered
        val comparator = Comparator<List<String>> { a, b ->
            val av = a.getOrElse(sortColumnIndex) { "" }
            val bv = b.getOrElse(sortColumnIndex) { "" }
            val an = av.toDoubleOrNull()
            val bn = bv.toDoubleOrNull()
            val cmp = if (an != null && bn != null) an.compareTo(bn) else av.compareTo(bv, ignoreCase = true)
            if (ascending) cmp else -cmp
        }
        return filtered.sortedWith(comparator)
    }

    fun profileColumns(columns: List<String>, rows: List<List<String>>): List<ColumnProfile> {
        return columns.mapIndexed { colIdx, name ->
            val values = rows.map { it.getOrElse(colIdx) { "" }.trim() }
            val nonEmpty = values.filter { it.isNotEmpty() && !it.equals("null", true) && !it.equals("nan", true) }
            val missing = values.size - nonEmpty.size
            val distinct = nonEmpty.toSet().size
            val nums = nonEmpty.mapNotNull { it.toDoubleOrNull() }
            val inferredType = when {
                nonEmpty.isEmpty() -> "empty"
                nonEmpty.all { it.equals("true", true) || it.equals("false", true) } -> "boolean"
                nums.size == nonEmpty.size && nonEmpty.all { it.toLongOrNull() != null } -> "int"
                nums.size == nonEmpty.size -> "float"
                else -> "string"
            }
            val isNumeric = inferredType == "int" || inferredType == "float"
            ColumnProfile(
                name = name,
                inferredType = inferredType,
                totalCount = values.size,
                missingCount = missing,
                distinctCount = distinct,
                minValue = if (isNumeric && nums.isNotEmpty()) nums.minOrNull() else null,
                maxValue = if (isNumeric && nums.isNotEmpty()) nums.maxOrNull() else null,
                meanValue = if (isNumeric && nums.isNotEmpty()) nums.average() else null,
                sample = nonEmpty.firstOrNull().orEmpty().take(28),
            )
        }
    }

    fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }

    fun parsePythonDependencies(workspaceRoot: File): List<PythonDependency> {
        val out = mutableListOf<PythonDependency>()
        val reqFile = File(workspaceRoot, "requirements.txt")
        if (reqFile.isFile) {
            runCatching {
                reqFile.readLines().forEach { line ->
                    val cleaned = line.substringBefore('#').trim()
                    if (cleaned.isNotEmpty() && !cleaned.startsWith("-")) {
                        val m = Regex("^([A-Za-z0-9._-]+)(.*)$").find(cleaned)
                        if (m != null) {
                            out.add(PythonDependency(cleaned, m.groupValues[1], m.groupValues[2].trim(), "requirements.txt"))
                        }
                    }
                }
            }
        }
        val pyproject = File(workspaceRoot, "pyproject.toml")
        if (pyproject.isFile) {
            runCatching {
                val text = pyproject.readText()
                val depsBlock = Regex("(?s)dependencies\\s*=\\s*\\[(.*?)]").find(text)?.groupValues?.get(1).orEmpty()
                Regex("\"([^\"]+)\"|'([^']+)'").findAll(depsBlock).forEach { match ->
                    val raw = match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
                    val m = Regex("^([A-Za-z0-9._-]+)(.*)$").find(raw)
                    if (m != null) {
                        out.add(PythonDependency(raw, m.groupValues[1], m.groupValues[2].trim(), "pyproject.toml"))
                    }
                }
            }
        }
        return out
    }

    fun formatDouble(v: Double?): String = if (v == null) "—" else String.format(Locale.US, "%.2f", v)
}
