package com.music.laya.desktop

import com.music.laya.data.HiddenSongs
import com.music.laya.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Songs the listener marked "Not interested": kept on this computer, newest first, and mirrored
 * into [HiddenSongs] so radio, Quick picks and Home leave them out. The app also takes them out of
 * the upcoming queue. A song played by hand still plays; Settings lists them, each with an undo.
 */
internal object DesktopNotInterested {
    private val persistence = DesktopPersistence()
    private val _songs = MutableStateFlow(persistence.notInterestedSongs())
    val songs: StateFlow<List<Song>> = _songs.asStateFlow()

    init {
        mirror()
    }

    fun contains(videoId: String): Boolean = _songs.value.any { it.videoId == videoId }

    fun add(song: Song) {
        if (contains(song.videoId)) return
        // Kept as a plain row: not where it was queued from, nor as a download.
        val kept = song.copy(queueTier = com.music.laya.data.model.QueueTier.CONTEXT, localUri = null, localPath = null)
        save(listOf(kept) + _songs.value)
        DesktopTrackLog.log("not interested: '${song.title}' by '${song.artist}' (${song.videoId})")
    }

    fun remove(videoId: String) {
        val left = _songs.value.filterNot { it.videoId == videoId }
        if (left.size == _songs.value.size) return
        save(left)
        DesktopTrackLog.log("not interested: undone for $videoId")
    }

    fun toggle(song: Song) = if (contains(song.videoId)) remove(song.videoId) else add(song)

    private fun save(songs: List<Song>) {
        _songs.value = songs
        persistence.saveNotInterestedSongs(songs)
        mirror()
    }

    private fun mirror() = HiddenSongs.set(_songs.value.mapTo(HashSet()) { it.videoId })
}
