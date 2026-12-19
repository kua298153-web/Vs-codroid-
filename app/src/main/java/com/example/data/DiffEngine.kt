package com.example.data

import com.example.model.DiffLine
import com.example.model.DiffLineKind

object DiffEngine {

    fun diff(oldText: String, newText: String): List<DiffLine> {
        val a = if (oldText.isEmpty()) emptyList() else oldText.split('\n')
        val b = if (newText.isEmpty()) emptyList() else newText.split('\n')

        // Keep DP bounded for very large files on mobile RAM
        if (a.size * b.size > 160_000) {
            return simpleFallbackDiff(a, b)
        }

        val m = a.size
        val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    1 + dp[i + 1][j + 1]
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    result.add(DiffLine(DiffLineKind.CONTEXT, i + 1, j + 1, a[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffLineKind.REMOVED, i + 1, null, a[i]))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffLineKind.ADDED, null, j + 1, b[j]))
                    j++
                }
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffLineKind.REMOVED, i + 1, null, a[i]))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffLineKind.ADDED, null, j + 1, b[j]))
            j++
        }
        return result
    }

    private fun simpleFallbackDiff(a: List<String>, b: List<String>): List<DiffLine> {
        val result = mutableListOf<DiffLine>()
        val max = maxOf(a.size, b.size)
        for (idx in 0 until max) {
            val oldLine = a.getOrNull(idx)
            val newLine = b.getOrNull(idx)
            when {
                oldLine == newLine && oldLine != null -> {
                    result.add(DiffLine(DiffLineKind.CONTEXT, idx + 1, idx + 1, oldLine))
                }
                else -> {
                    if (oldLine != null) result.add(DiffLine(DiffLineKind.REMOVED, idx + 1, null, oldLine))
                    if (newLine != null) result.add(DiffLine(DiffLineKind.ADDED, null, idx + 1, newLine))
                }
            }
        }
        return result
    }
}
