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

    fun parseCsvOrTsv(content: String, delimiter: Char, maxRows: Int = DEFAULT_MAX_ROWS): DatasetPreview {
        val allLines = content.replace("\r\n", "\n").replace('\r', '\n').split('\n').filter { it.isNotEmpty() }
        if (allLines.isEmpty()) {
            return DatasetPreview(if (delimiter == '\t') "TSV" else "CSV", emptyList(), emptyList(), 0, false, emptyList())
        }
        val headers = splitDelimitedLine(allLines.first(), delimiter)
        val dataLines = allLines.drop(1)
        val truncated = dataLines.size > maxRows
        val rows = dataLines.take(maxRows).map { line ->
            val parsed = splitDelimitedLine(line, delimiter)
            List(headers.size) { idx -> parsed.getOrElse(idx) { "" } }
        }
        return DatasetPreview(
            format = if (delimiter == '\t') "TSV" else "CSV",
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
