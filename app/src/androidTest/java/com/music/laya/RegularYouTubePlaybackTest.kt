package com.music.laya

import android.content.ComponentName
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.music.laya.data.innertube.RegularYouTube
import com.music.laya.data.model.SearchResult
import com.music.laya.playback.PlaybackService
import com.music.laya.playback.toDirectYouTubeMediaItem
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Actual Media3 decode/seek/next, beyond a URL probe; opt in with layaLiveYouTube. */
@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class RegularYouTubePlaybackTest {
    @Test fun publicAudioPlaysSeeksAndAdvancesThroughTheService() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("layaLiveYouTube") == "true")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val songs = withTimeout(30_000) { RegularYouTube.search("NewJeans Ditto official audio") }
            .filterIsInstance<SearchResult.Track>().map { it.song }
        assertTrue(songs.isNotEmpty())
        val selected = songs.first()
        val future = withContext(Dispatchers.Main) {
            MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync()
        }
        val controller = withContext(Dispatchers.IO) { future.get(15, TimeUnit.SECONDS) }
        try {
            suspend fun awaitPosition(min: Long, index: Int) = withTimeout(45_000) {
                while (true) {
                    val ready = withContext(Dispatchers.Main) {
                        controller.playerError?.let { fail("Media3 playback error: ${it.errorCodeName}") }
                        controller.playbackState == Player.STATE_READY && controller.currentMediaItemIndex == index && controller.currentPosition >= min
                    }
                    if (ready) break
                    delay(100)
                }
            }
            withContext(Dispatchers.Main) {
                controller.volume = 0f
                controller.repeatMode = Player.REPEAT_MODE_OFF
                controller.setMediaItems(listOf(
                    selected.copy(queueEntryId = UUID.randomUUID().toString()).toDirectYouTubeMediaItem(),
                    selected.copy(queueEntryId = UUID.randomUUID().toString()).toDirectYouTubeMediaItem(),
                ))
                controller.prepare(); controller.play()
            }
            awaitPosition(1_000, 0)
            withContext(Dispatchers.Main) { controller.seekTo(10_000) }
            awaitPosition(10_500, 0)
            withContext(Dispatchers.Main) { controller.seekToNextMediaItem() }
            awaitPosition(500, 1)
            withContext(Dispatchers.Main) {
                assertTrue(controller.isPlaying)
                assertEquals(selected.videoId, controller.currentMediaItem?.mediaId)
            }
        } finally {
            withContext(Dispatchers.Main) {
                controller.pause(); controller.stop(); controller.clearMediaItems(); controller.release()
            }
        }
    }
}
