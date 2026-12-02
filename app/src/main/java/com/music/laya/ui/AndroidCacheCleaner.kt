package com.music.laya.ui

import android.content.Context
import com.music.laya.data.settings.IosCustomization
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object AndroidCacheCleaner {
    suspend fun sizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        listOf(context.cacheDir, java.io.File(context.noBackupFilesDir, "audio_cache"))
            .sumOf { root -> root.walkTopDown().filter { it.isFile }.sumOf { it.length() } }
    }
    /** As on iOS: first launch starts the clock; due maintenance runs on app startup. */
    fun clearIfDue() {
        val now = System.currentTimeMillis()
        val last = IosCustomization.cacheClearedAtMs
        if (last == 0L) { IosCustomization.cacheClearedAtMs = now; return }
        val days = IosCustomization.cacheAutoClearDays.value
        if (days > 0 && now - last >= days * 24 * 60 * 60_000L) AndroidSettingsHost.clearCaches(notify = false)
    }
}
