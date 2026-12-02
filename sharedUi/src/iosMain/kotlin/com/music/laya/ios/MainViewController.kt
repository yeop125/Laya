package com.music.laya.ios

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.window.ComposeUIViewController
import com.music.laya.sharedui.resources.Res
import com.music.laya.sharedui.resources.lossless_verify_expired_notice
import com.music.laya.sharedui.resources.lossless_verify_rejected_notice
import com.music.laya.ui.theme.SFProDisplay
import kotlinx.coroutines.runBlocking
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.svg.SvgDecoder
import com.music.laya.ui.screens.DetailExtras
import com.music.laya.data.DebugLog
import com.music.laya.data.stats.ArtistFacts
import com.music.laya.data.stats.ListeningStats
import com.music.laya.data.TrackLog
import com.music.laya.data.innertube.InnerTubeXResolver
import com.music.laya.data.lyrics.LyricsTranslation
import com.music.laya.data.sources.lossless.VerificationLoss
import com.music.laya.ui.AppUi
import com.music.laya.ui.player.PlayerPlatform
import com.music.laya.ui.screens.SettingsExtras
import com.music.laya.playback.karaoke.KaraokeModel
import com.music.laya.playback.karaoke.KaraokeStems
import okio.Path.Companion.toPath
import platform.Foundation.NSBundle
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIViewController
import com.music.laya.data.settings.AppSettings
import com.music.laya.data.sources.SourceRegistry
import com.music.laya.data.sources.lossless.DashAudio
import com.music.laya.data.sources.lossless.LosslessStore
import com.music.laya.data.settings.AppSettingsHost
import com.russhwolf.settings.NSUserDefaultsSettings
import kotlinx.coroutines.launch

private const val IMAGE_CACHE_BYTES = 100L * 1024 * 1024

/** Entry point called from Swift: hosts the UI with the Swift-side AVFoundation [engine]; [onStatusBarLight] tells the host VC which status bar icon colour the screen needs. */
@OptIn(ExperimentalComposeUiApi::class)
fun MainViewController(
    engine: AudioEngine,
    cast: CastNative,
    /** Serves an HLS index on loopback; every segment is fetched with [headers] through the app's own URLSession. */
    registerTidalHls: (playlist: String, segments: List<String>, headers: Map<String, String>) -> String?,
    onStatusBarLight: (Boolean) -> Unit,
): UIViewController {
    // Not NSLog: Kotlin strings passed through its C varargs crash (EXC_BAD_ACCESS).
    DebugLog.sink = DebugLog.Sink { level, tag, message, error -> println("$tag/$level: $message ${error ?: ""}") }
    TrackLog.echo = { level, tag, message, error -> println("$tag/$level: $message ${error ?: ""}") }
    val dir = NSFileManager.defaultManager
        .URLsForDirectory(NSApplicationSupportDirectory, NSUserDomainMask).first().let { (it as platform.Foundation.NSURL).path!! }
    val caches = NSFileManager.defaultManager
        .URLsForDirectory(NSCachesDirectory, NSUserDomainMask).first().let { (it as platform.Foundation.NSURL).path!! }.toPath()
    // Android's image cache, sized as Android's. Coil's own default sat in tmp/ at up to 2% of the disk.
    SingletonImageLoader.setSafe { ctx ->
        ImageLoader.Builder(ctx).components { add(KtorNetworkFetcherFactory()); add(SvgDecoder.Factory()) }
            .diskCache { coil3.disk.DiskCache.Builder().directory(caches / "image_cache").maxSizeBytes(IMAGE_CACHE_BYTES).build() }
            .build()
    }
    runCatching { okio.FileSystem.SYSTEM.deleteRecursively(okio.FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "coil3_disk_cache") }
    LyricsTranslation.cacheDir = caches
    IosSongCache.install(engine, kotlinx.coroutines.MainScope())
    com.music.laya.data.aifilter.AiSongs.warmUp()
    InnerTubeXResolver.init(
        filesDir = dir.toPath(),
        // ponytail: in-memory, so cached player config is refetched each launch; NSUserDefaults when that hurts.
        store = object : InnerTubeXResolver.ConfigStore {
            private val m = mutableMapOf<String, Any>()
            override fun getString(key: String) = m[key] as? String
            override fun getLong(key: String) = m[key] as? Long
            override fun putString(key: String, value: String) { m[key] = value }
            override fun putLong(key: String, value: Long) { m[key] = value }
        },
        poTokenProvider = null,
    )
    KaraokeModel.install { NSBundle.mainBundle.pathForResource("UVR_MDXNET_9482", "onnx")!! }
    KaraokeStems.install(LyricsTranslation.cacheDir!!.div("karaoke"))
    KaraokeStems.exactClock = true // IosDsp counts the tap's frames, so the offset holds across seeks
    AppSettings.init(
        NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults),
        object : AppSettingsHost() {
            override val signatureApiUrl = SIGNATURE_API_URL
            override val lastfmApiKey = LASTFM_API_KEY
            override val lastfmSecret = LASTFM_SECRET
        },
    )
    com.music.laya.data.settings.IosCustomization.install(NSUserDefaultsSettings(NSUserDefaults.standardUserDefaults),
        if (com.music.laya.platform.systemLanguageTag().startsWith("ko")) "ko" else "en",
        defaultFontSize = if (platform.UIKit.UIDevice.currentDevice.userInterfaceIdiom == platform.UIKit.UIUserInterfaceIdiomPad) 48 else 34,
        defaultRegularYouTubeOnly = NSBundle.mainBundle.objectForInfoDictionaryKey("LayaDefaultRegularYouTubeOnly") == "YES",
    )
    IosNative.host?.applyLanguage(com.music.laya.data.settings.IosCustomization.language.value)
    IosNative.host?.setCarScreenOn(com.music.laya.data.settings.IosCustomization.keepCarScreenOn.value)
    IosCacheCleaner.clearIfDue()
    // Falls back to the built-in signature server when a saved one is down.
    kotlinx.coroutines.MainScope().launch { com.music.laya.data.canvas.ArtistSignatureRepository.refreshServer() }
    // The device's own listening record (Replay), under Application Support the way Android keeps it in filesDir.
    ListeningStats.init(dir.toPath() / ListeningStats.DIRECTORY)
    ArtistFacts.init(dir.toPath() / ArtistFacts.FILE_NAME)
    watchIosConnection()
    IosParty.install()
    com.music.laya.ui.screens.PartyPlatform.host = IosPartyPlatform
    // Keychain-backed sessions, their reload, and the renewal reminders (IosLosslessBackground).
    IosLosslessBackground.startSessions()
    LosslessStore.tidalPlaybackUrl = { manifest ->
        runCatching { DashAudio.parse(manifest, requireFlac = true) }.getOrNull()?.let { plan ->
            val playlist = DashAudio.playlist(plan) { "segment-$it.m4s" }
            registerTidalHls(playlist, listOf(plan.initialization) + plan.media, emptyMap())
                ?.also { IosDownloads.rememberDash(it, plan) }
        }
    }
    IosLongStream.register = registerTidalHls
    SourceRegistry.init(IosSourcesHost)
    com.music.laya.data.sources.LosslessSource.watchExpiry(kotlinx.coroutines.MainScope()) { provider ->
        val notice = if (provider.session.verificationLoss.value == VerificationLoss.Rejected) {
            Res.string.lossless_verify_rejected_notice
        } else {
            Res.string.lossless_verify_expired_notice
        }
        IosPlayerHost.showMessage(org.jetbrains.compose.resources.getString(notice, provider.label))
    }
    // Names only, in the order they are asked: addon addresses carry their owner's token.
    TrackLog.sourcesLine = {
        val player = IosPlayer.instance
        val substitution = player?.song?.let(player::canSubstitute) ?: false
        "sources: " + SourceRegistry.active().joinToString(" > ") { it.displayName }.ifEmpty { "none" } +
            " substitution=$substitution mode=${com.music.laya.data.settings.IosCustomization.playbackMode.value.name}"
    }
    DetailExtras.host = IosDetailHost
    IosSpotify.restore()
    com.music.laya.playback.smart.AnalysisLog.install { m, e -> println("Analysis: $m ${e ?: ""}") }
    IosAuth.restore() // Keychain session -> Innertube, before the first request
    AppUi.install(IosAppUiHost)
    SettingsExtras.host = IosSettingsHost
    PlayerPlatform.install(IosPlayerHost)
    IosRoute.engine = engine
    IosCast.install(cast)
    // Same bundled SF Pro Display Android installs in LayaApplication; read up front so the theme sees it on first composition.
    SFProDisplay = FontFamily(
        mapOf(400 to "regular", 500 to "medium", 600 to "semibold", 700 to "bold", 800 to "heavy").map { (w, n) ->
            Font("sf_pro_display_$n", runBlocking { Res.readBytes("font/sf_pro_display_$n.otf") }, FontWeight(w))
        },
    )
    // Not opaque: an opaque Metal layer clears to white wherever nothing is drawn, which shows as a white band
    // while the canvas resizes on rotation. Transparent lets the host's black background show instead.
    return ComposeUIViewController(configure = { opaque = false }) {
        val language = com.music.laya.data.settings.IosCustomization.language.collectAsState().value
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
            key(language) { LayaIosApp(engine, onStatusBarLight) }
            com.music.laya.ui.components.ColdStartSplash(waitFor = IosSplashGate.ready)
        }
    }
}
