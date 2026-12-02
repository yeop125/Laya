package com.music.laya.data.settings

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow

enum class IosPlaybackMode {
    YOUTUBE_MUSIC,
    REGULAR_YOUTUBE,
    REGULAR_YOUTUBE_WITH_ADDONS;

    val usesRegularYouTube: Boolean get() = this != YOUTUBE_MUSIC
}

/** Player customizations installed by each mobile host. The historical iOS keys remain compatible. */
object IosCustomization {
    var installed = false; private set
    private var store: Settings? = null
    private var prefix = "ios_"
    val language = MutableStateFlow("en")
    val hideParty = MutableStateFlow(false)
    val hideVideo = MutableStateFlow(false)
    val openPlayer = MutableStateFlow(true)
    val playbackMode = MutableStateFlow(IosPlaybackMode.YOUTUBE_MUSIC)
    val downloadLikes = MutableStateFlow(false)
    val keepCarScreenOn = MutableStateFlow(false)
    val showLyricsProvider = MutableStateFlow(true)
    val separateFonts = MutableStateFlow(false)
    val customFontSizeKeys = MutableStateFlow<Set<String>>(emptySet())
    val fontSize = MutableStateFlow(34)
    val fontWeight = MutableStateFlow(800)
    val koreanSize = MutableStateFlow(34)
    val koreanWeight = MutableStateFlow(800)
    val latinSize = MutableStateFlow(34)
    val latinWeight = MutableStateFlow(800)
    /** Days between automatic cache clears on iOS, one of [CACHE_AUTO_CLEAR_DAYS]; 0 is off (#27). */
    val cacheAutoClearDays = MutableStateFlow(0)
    val CACHE_AUTO_CLEAR_DAYS = listOf(0, 1, 7, 30)

    fun install(
        settings: Settings,
        defaultLanguage: String,
        defaultFontSize: Int = 34,
        keyPrefix: String = "ios_",
        defaultRegularYouTubeOnly: Boolean = false,
    ) {
        prefix = keyPrefix
        store = settings
        installed = true
        language.value = settings.getString("app_language_override", defaultLanguage).let { if (it == "ko") "ko" else "en" }
        listOf("hide_party" to hideParty, "hide_video" to hideVideo,
            "open_player" to openPlayer, "download_likes" to downloadLikes, "keep_car_screen_on" to keepCarScreenOn,
            "separate_fonts" to separateFonts).forEach { (key, flow) ->
            flow.value = settings.getBoolean("$prefix$key", key in setOf("hide_party", "hide_video", "open_player"))
        }
        val savedMode = settings.getStringOrNull("${prefix}playback_mode")
        // The two regular YouTube routes are one now: YouTube, using the lossless sources when any are on and going
        // straight to YouTube when none are. A saved YouTube-only choice reads as it.
        playbackMode.value = (IosPlaybackMode.entries.firstOrNull { it.name == savedMode }
            ?: if (settings.getBoolean("${prefix}regular_youtube_only", defaultRegularYouTubeOnly)) {
                IosPlaybackMode.REGULAR_YOUTUBE_WITH_ADDONS
            } else IosPlaybackMode.YOUTUBE_MUSIC)
            .let { if (it == IosPlaybackMode.REGULAR_YOUTUBE) IosPlaybackMode.REGULAR_YOUTUBE_WITH_ADDONS else it }
        // Preserve an older decision to hide either part when merging the two switches.
        showLyricsProvider.value = settings.getBoolean("${prefix}show_lyrics_provider",
            settings.getBoolean("${prefix}show_lyrics_source", true) && settings.getBoolean("${prefix}show_lyrics_change", true))
        settings.putBoolean("${prefix}show_lyrics_provider", showLyricsProvider.value)
        customFontSizeKeys.value = setOf("font_size", "korean_size", "latin_size").filter { settings.hasKey("$prefix$it") }.toSet()
        listOf("font_size" to fontSize, "font_weight" to fontWeight, "korean_size" to koreanSize,
            "korean_weight" to koreanWeight, "latin_size" to latinSize, "latin_weight" to latinWeight).forEach { (key, flow) ->
            val range = if (key.endsWith("size")) 18..52 else 100..900
            flow.value = settings.getInt("$prefix$key", if (key.endsWith("size")) defaultFontSize else 800).coerceIn(range)
        }
        cacheAutoClearDays.value = settings.getInt("${prefix}cache_auto_clear_days", 0).takeIf { it in CACHE_AUTO_CLEAR_DAYS } ?: 0
    }

    fun setCacheAutoClearDays(days: Int) {
        if (days !in CACHE_AUTO_CLEAR_DAYS) return
        store?.putInt("${prefix}cache_auto_clear_days", days)
        cacheAutoClearDays.value = days
    }

    fun setPlaybackMode(choice: IosPlaybackMode) {
        val mode = if (choice == IosPlaybackMode.REGULAR_YOUTUBE) IosPlaybackMode.REGULAR_YOUTUBE_WITH_ADDONS else choice
        store?.putString("${prefix}playback_mode", mode.name)
        playbackMode.value = mode
    }

    /** When the cache was last cleared, by hand or automatically; 0 before the first time. */
    var cacheClearedAtMs: Long
        get() = store?.getLong("${prefix}cache_cleared_at", 0L) ?: 0L
        set(value) { store?.putLong("${prefix}cache_cleared_at", value) }

    fun set(key: String, flow: MutableStateFlow<Boolean>, value: Boolean) { store?.putBoolean("$prefix$key", value); flow.value = value }
    fun set(key: String, flow: MutableStateFlow<Int>, value: Int) {
        store?.putInt("$prefix$key", value)
        if (key in setOf("font_size", "korean_size", "latin_size")) customFontSizeKeys.value = customFontSizeKeys.value + key
        flow.value = value
    }
    fun setLanguage(value: String) { if (value in setOf("ko", "en")) { store?.putString("app_language_override", value); language.value = value } }
}
