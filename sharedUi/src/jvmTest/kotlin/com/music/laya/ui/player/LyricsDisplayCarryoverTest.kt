package com.music.laya.ui.player

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.music.laya.data.lyrics.LyricLine
import com.music.laya.data.settings.LyricsDisplayMode
import com.music.laya.ui.haptics.Haptics
import java.lang.reflect.Proxy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalComposeUiApi::class)
class LyricsDisplayCarryoverTest {
    @Test fun carryoverWaitsForLyricsAndKeepsTheChoiceThroughInapplicableTracks() {
        val retained = MutableStateFlow<LyricsDisplayMode?>(null)
        val settings = Proxy.newProxyInstance(
            PlayerSettingsSource::class.java.classLoader,
            arrayOf(PlayerSettingsSource::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getReduceAnimation" -> MutableStateFlow(true)
                "getTranslationLanguage" -> MutableStateFlow("en")
                "getRetainedLyricsMode" -> retained
                "retainLyricsMode" -> if (retained.value != null) {
                    retained.value = args[0] as LyricsDisplayMode
                } else Unit
                else -> error("Unexpected setting ${method.name}")
            }
        } as PlayerSettingsSource
        val requests = mutableListOf<String>()
        val host = Proxy.newProxyInstance(
            PlayerHost::class.java.classLoader,
            arrayOf(PlayerHost::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getSettings" -> settings
                "translateLyrics" -> {
                    requests += "translate:" + args[0]
                    if (args[0] == "english") LyricsTranslationResult.SameLanguage("en")
                    else LyricsTranslationResult.Translated(listOf(LyricLine(0, "translated:" + args[0])))
                }
                "romanizeLyrics" -> {
                    requests += "romanize:" + args[0]
                    LyricsRomanizationResult.Romanized(listOf(LyricLine(0, "romanized:" + args[0])))
                }
                else -> error("Unexpected host call ${method.name}")
            }
        } as PlayerHost
        val previous = runCatching { PlayerPlatform.host }.getOrNull()
        PlayerPlatform.install(host)
        try {
            val track = mutableStateOf("first")
            val lyrics = mutableStateOf<List<LyricLine>?>(listOf(LyricLine(0, "원문")))
            val haptics = Haptics()
            lateinit var ui: LyricsTranslationUi
            val scene = ImageComposeScene(16, 16, Density(1f)) {
                ui = rememberLyricsTranslation(track.value, lyrics.value, null, false, "", haptics)
            }
            try {
                var frame = 0L
                fun render() {
                    repeat(6) { scene.render(++frame * 16_000_000L).close() }
                }
                fun changeTrack(id: String) {
                    track.value = id
                    lyrics.value = null
                    render()
                    assertNull(ui.subLines)
                    lyrics.value = listOf(LyricLine(0, "Lyrics for " + id))
                    render()
                }
                render()
                ui.toggleRomanization()
                render()
                assertEquals("romanized:first", ui.subLines?.single()?.text)
                changeTrack("second")
                assertNull(ui.subLines)
                assertEquals(listOf("romanize:first"), requests)

                retained.value = LyricsDisplayMode.Original
                render()
                ui.toggleTranslation()
                render()
                assertEquals("translated:second", ui.subLines?.single()?.text)
                changeTrack("english")
                assertNull(ui.subLines)
                assertEquals(LyricsDisplayMode.Translated, retained.value)
                changeTrack("fourth")
                assertEquals("translated:fourth", ui.subLines?.single()?.text)
                ui.toggleRomanization()
                render()
                changeTrack("fifth")
                assertEquals("romanized:fifth", ui.subLines?.single()?.text)
                ui.toggleRomanization()
                render()
                changeTrack("sixth")
                assertNull(ui.subLines)
                assertEquals(LyricsDisplayMode.Original, retained.value)
                assertEquals(
                    listOf("romanize:first", "translate:second", "translate:english", "translate:fourth", "romanize:fourth", "romanize:fifth"),
                    requests,
                )
            } finally {
                scene.close()
            }
        } finally {
            previous?.let(PlayerPlatform::install)
        }
    }
}
