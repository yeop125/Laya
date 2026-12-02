package com.music.laya.ios

import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.music.laya.data.settings.IosCustomization
import com.music.laya.platform.currentTimeMillis
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURLCache
import platform.Foundation.NSUserDomainMask
import platform.Foundation.timeIntervalSinceNow

/**
 * Settings' Clear cache, and the same on a schedule (#27): images, the network cache, streamed audio, lyrics
 * translations and whatever else iOS keeps in Caches and tmp. Downloads live in Application Support and are
 * never touched.
 *
 * Each cache that has an owner is emptied through it (Coil's, NSURLCache, the Swift [clearStreamCache]), so
 * none is left with an index pointing at deleted files; their folders are then left alone. Everything else is
 * removed, except what changed in the last [RECENT_SECONDS], which may be a file something is writing now.
 */
@OptIn(ExperimentalForeignApi::class)
object IosCacheCleaner {
    /** Set by the app: StreamCache.clearIdle, which keeps the streams being read. */
    var clearStreamCache: (() -> Unit)? = null

    private const val STREAM_FOLDER = "laya-stream"
    private const val RECENT_SECONDS = 10 * 60.0
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    private val fm get() = NSFileManager.defaultManager
    private fun caches(): String? = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String
    private fun roots(): List<String> = listOfNotNull(caches(), NSTemporaryDirectory().trimEnd('/'))

    /** What Caches and tmp hold now, in bytes. */
    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { roots().sumOf(::folderSize) }

    suspend fun clear() {
        val images = SingletonImageLoader.get(PlatformContext.INSTANCE)
        images.memoryCache?.clear()
        withContext(Dispatchers.IO) {
            val imageFolder = images.diskCache?.directory?.toString()?.trimEnd('/')
            images.diskCache?.clear()
            NSURLCache.sharedURLCache.removeAllCachedResponses()
            clearStreamCache?.invoke()
            val bundleId = platform.Foundation.NSBundle.mainBundle.bundleIdentifier
            for (root in roots()) {
                val names = fm.contentsOfDirectoryAtPath(root, null)?.filterIsInstance<String>() ?: continue
                for (name in names) {
                    val path = "$root/$name"
                    // Owned caches, emptied above: their folders stay for their owners to write into.
                    if (name == STREAM_FOLDER || name == bundleId || path == imageFolder) continue
                    if (recentlyChanged(path)) continue
                    fm.removeItemAtPath(path, null)
                }
            }
        }
        IosCustomization.cacheClearedAtMs = currentTimeMillis()
    }

    /** At launch: clears when the chosen number of days has gone by since the last clear. */
    fun clearIfDue() {
        val days = IosCustomization.cacheAutoClearDays.value
        val last = IosCustomization.cacheClearedAtMs
        val now = currentTimeMillis()
        // The first launch with the setting on starts the clock rather than clearing at once.
        if (last == 0L) { IosCustomization.cacheClearedAtMs = now; return }
        if (days == 0 || now - last < days * DAY_MS) return
        MainScope().launch { runCatching { clear() } }
    }

    private fun recentlyChanged(path: String): Boolean {
        val changed = fm.attributesOfItemAtPath(path, null)?.get(NSFileModificationDate) as? NSDate ?: return false
        return -changed.timeIntervalSinceNow < RECENT_SECONDS
    }

    private fun folderSize(root: String): Long {
        val walk = fm.enumeratorAtPath(root) ?: return 0L
        var total = 0L
        while (true) {
            val name = walk.nextObject() as? String ?: break
            total += (fm.attributesOfItemAtPath("$root/$name", null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L
        }
        return total
    }
}
