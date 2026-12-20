package com.example.data

import android.os.Build
import java.util.concurrent.TimeUnit

/**
 * API 24-safe wrappers for java.lang.Process methods introduced in Android API 26
 * (`isAlive`, `waitFor(timeout, unit)`, `destroyForcibly`).
 * Avoids NoSuchMethodError on Android 7.0–7.1 (API 24–25) while using native calls on API 26+.
 */
object ProcessCompat {

    fun isAlive(process: Process?): Boolean {
        if (process == null) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.isAlive
        } else {
            try {
                process.exitValue()
                false
            } catch (_: IllegalThreadStateException) {
                true
            }
        }
    }

    fun waitFor(process: Process, timeout: Long, unit: TimeUnit): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return process.waitFor(timeout, unit)
        }
        val startNanos = System.nanoTime()
        var remainingNanos = unit.toNanos(timeout)
        do {
            try {
                process.exitValue()
                return true
            } catch (_: IllegalThreadStateException) {
                if (remainingNanos > 0L) {
                    val sleepMs = Math.min(TimeUnit.NANOSECONDS.toMillis(remainingNanos) + 1L, 50L)
                    try {
                        Thread.sleep(sleepMs)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return false
                    }
                }
            }
            remainingNanos = unit.toNanos(timeout) - (System.nanoTime() - startNanos)
        } while (remainingNanos > 0L)
        return false
    }

    fun destroyForcibly(process: Process) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            process.destroyForcibly()
        } else {
            process.destroy()
        }
    }
}
