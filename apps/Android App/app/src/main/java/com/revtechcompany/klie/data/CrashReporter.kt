package com.revtechcompany.klie.data

import android.content.Context

/**
 * Crash diagnostics for the on-device engines. Never throws: every call is
 * failure-swallowed so diagnostics can never crash the app they observe.
 *
 * - breadcrumb/event: appended to filesDir/crashes/engine_log.txt (the same
 *   file the native death-note writer uses), rotated at 256 KB.
 * - nativeCrashCount: counts native-side deaths. LlamaEngine drops into a
 *   minimal prompt budget at >= 2 so the next attempt survives on weak
 *   devices. Incremented by whoever detects the death (engine log watcher /
 *   load-failure path); until wired it stays 0 and normal budgets apply.
 */
object CrashReporter {

    private const val PREFS = "klie_crashes"
    private const val KEY_NATIVE_COUNT = "native_crash_count"
    private const val MAX_LOG_BYTES = 256 * 1024L

    fun breadcrumb(context: Context, stage: String) {
        append(context, "[crumb] $stage")
    }

    fun event(context: Context, tag: String, message: String) {
        append(context, "[$tag] $message")
    }

    fun nativeCrashCount(context: Context): Int = runCatching {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_NATIVE_COUNT, 0)
    }.getOrDefault(0)

    fun resetNativeCrashCount(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_NATIVE_COUNT, 0).apply()
        }
    }

    fun recordNativeCrash(context: Context) {
        runCatching {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val next = prefs.getInt(KEY_NATIVE_COUNT, 0) + 1
            prefs.edit().putInt(KEY_NATIVE_COUNT, next).apply()
            append(context, "[llama] native crash #$next recorded")
        }
    }

    private fun append(context: Context, line: String) {
        runCatching {
            val dir = java.io.File(context.applicationContext.filesDir, "crashes")
            dir.mkdirs()
            val log = java.io.File(dir, "engine_log.txt")
            if (log.exists() && log.length() > MAX_LOG_BYTES) {
                // Rotate: keep the most recent half.
                val text = runCatching { log.readText() }.getOrNull().orEmpty()
                log.writeText(text.takeLast((MAX_LOG_BYTES / 2).toInt()))
            }
            log.appendText("${System.currentTimeMillis()} $line\n")
        }
    }
}
