package com.music.laya

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.music.laya.data.innertube.RegularYouTube
import com.music.laya.data.innertube.StreamResolver
import com.music.laya.data.model.SearchResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in network smoke test: -e layaLiveYouTube true. Never requires an account. */
@RunWith(AndroidJUnit4::class)
class RegularYouTubePublicTest {
    @Test fun publicAlbumArtistAndMixResolveWithoutAnAccount() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("layaLiveYouTube") == "true")
        withTimeout(90_000) {
            val hits = RegularYouTube.search("NewJeans Get Up")
            val albums = hits.filterIsInstance<SearchResult.Browse>().map { it.item }
            val album = albums.first { RegularYouTube.isAlbumPlaylist(it.browseId) }
            val tracks = RegularYouTube.allLibrarySongs(album.browseId)
            assertTrue("Album has playable public rows", tracks.isNotEmpty() && tracks.all { it.isRegularYouTube })
            val seed = tracks.first()
            val artist = RegularYouTube.artist(seed, seed.artistId, seed.artist)
            assertTrue("Channel has playable uploads", artist?.songs?.any { it.isRegularYouTube } == true)
            val mix = RegularYouTube.autoplay(seed)
            assertTrue("Mix has new recommendations", mix.isNotEmpty() && mix.all { it.videoId != seed.videoId })
        }
    }

    @Test fun publicSearchReturnsPlayableAudioAndReusesItsPreparedUrl() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("layaLiveYouTube") == "true")
        val originalLocale = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.KOREAN)
        try { withTimeout(90_000) {
            val songs = RegularYouTube.search("NewJeans Ditto official audio").filterIsInstance<SearchResult.Track>().map { it.song }
            assertTrue("Public YouTube must return music results", songs.isNotEmpty())
            val song = songs.first()
            assertTrue(song.isRegularYouTube)
            RegularYouTube.register(song)
            val audio = RegularYouTube.resolve(song, lowQuality = false)
            assertTrue(audio.url.startsWith("https://"))
            assertTrue("Resolved URL must serve audio bytes", StreamResolver.probePlaybackUrl(url = audio.url, videoId = song.videoId, headers = audio.headers, allowProgressiveMp4 = audio.mime == "video/mp4"))
            assertEquals(audio.url, RegularYouTube.resolve(song, lowQuality = false).url)
        } } finally { java.util.Locale.setDefault(originalLocale) }
    }
}
