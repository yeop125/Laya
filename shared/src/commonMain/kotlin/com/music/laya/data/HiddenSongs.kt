package com.music.laya.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Songs the listener marked "Not interested". Each platform keeps the list itself and mirrors the
 * ids here, so what the shared repository fetches — radio, Quick picks, Home — leaves them out.
 * Search does not: a song asked for by name is shown.
 */
object HiddenSongs {
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    fun set(ids: Set<String>) {
        _ids.value = ids
    }

    fun isHidden(videoId: String?): Boolean = videoId != null && videoId in _ids.value

    /** [items] without the hidden songs; [videoId] null keeps an item. */
    fun <T> keep(items: List<T>, videoId: (T) -> String?): List<T> {
        val hidden = _ids.value
        if (hidden.isEmpty()) return items
        return items.filter { videoId(it)?.let { id -> id !in hidden } ?: true }
    }
}
