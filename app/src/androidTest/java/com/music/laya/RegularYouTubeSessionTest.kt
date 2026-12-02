package com.music.laya

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.music.laya.auth.GoogleAccountSession
import com.music.laya.auth.sessionsFromJson
import com.music.laya.auth.toJson
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegularYouTubeSessionTest {
    @Test fun ordinaryYouTubeCookiesStayWithTheirOwnAccount() {
        val sessions = listOf(
            GoogleAccountSession("one", "SAPISID=one", youTubeCookie = "SAPISID=one; PREF=one"),
            GoogleAccountSession("two", "SAPISID=two", youTubeCookie = "SAPISID=two; PREF=two"),
        )
        val restored = sessionsFromJson(sessions.toJson())
        assertEquals(sessions, restored)
        assertNotEquals(restored[0].youTubeCookie, restored[1].youTubeCookie)
    }

    @Test fun oldMusicSessionsKeepWorkingAndRequireTheirOwnYouTubeCookie() {
        val restored = sessionsFromJson("""[{"id":"legacy","cookie":"SAPISID=old","profiles":[]}]""")
        assertEquals("SAPISID=old", restored.single().cookie)
        assertNull(restored.single().youTubeCookie)
    }
    @Test fun playbackRouteFollowsTheQueuedSongInsteadOfAnOldSearchHit() {
        val prefs = com.music.laya.data.settings.IosCustomization
        val before = prefs.playbackMode.value
        try {
            prefs.setPlaybackMode(com.music.laya.data.settings.IosPlaybackMode.YOUTUBE_MUSIC)
            val song = com.music.laya.data.model.Song("AbCdEfGhI12", "Fixture", "Artist", null, isRegularYouTube = true)
            com.music.laya.data.innertube.RegularYouTube.register(song)
            assertTrue(com.music.laya.data.innertube.RegularYouTube.shouldResolve(song.videoId))
            com.music.laya.data.innertube.RegularYouTube.register(song.copy(isRegularYouTube = false))
            assertFalse(com.music.laya.data.innertube.RegularYouTube.shouldResolve(song.videoId))
        } finally { prefs.setPlaybackMode(before) }
    }

}
