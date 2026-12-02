package com.music.laya.ios

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.music.laya.data.YtMusicRepository
import com.music.laya.data.model.Song
import com.music.laya.data.model.SongMenu
import kotlinx.coroutines.launch

private enum class RemovalKind { Playlist, Library }

@Composable
internal fun IosRemovalActions(
    song: Song,
    playlistOwned: Boolean?,
    onChanged: () -> Unit,
    onDismissMenu: () -> Unit,
    row: @Composable (ImageVector, String, Boolean, () -> Unit) -> Unit,
) {
    val session by IosAuth.sessionVersion.collectAsState()
    val signedIn by IosAuth.signedIn.collectAsState()
    if (!signedIn || song.localUri != null || song.isRegularYouTube) return

    val scope = rememberCoroutineScope()
    val browseId = song.playbackSourceId?.takeIf { it.startsWith("VL") }
    var menu by remember(song.videoId, session) { mutableStateOf<SongMenu?>(null) }
    var fetchedSlot by remember(browseId, song.videoId, song.setVideoId, session) { mutableStateOf<String?>(null) }
    var confirmation by remember(browseId, song.videoId, song.setVideoId, session) { mutableStateOf<RemovalKind?>(null) }
    var busy by remember(browseId, song.videoId, song.setVideoId, session) { mutableStateOf(false) }

    LaunchedEffect(song.videoId, session) {
        menu = YtMusicRepository.songMenu(song.videoId).getOrNull()
    }
    LaunchedEffect(browseId, song.videoId, song.setVideoId, playlistOwned, session) {
        if (browseId == null || playlistOwned == false || (playlistOwned == true && song.setVideoId != null)) {
            return@LaunchedEffect
        }
        val version = session
        val page = YtMusicRepository.browseSongs(browseId).getOrNull()
        if (page?.owned == true && IosAuth.sessionVersion.value == version) {
            // A stored playlist slot identifies the exact occurrence, even beyond the first page.
            fetchedSlot = song.setVideoId ?: page.songs.singleOrNull { it.videoId == song.videoId }?.setVideoId
        }
    }

    val playlistSlot = when (playlistOwned) {
        true -> song.setVideoId ?: fetchedSlot
        false -> null
        null -> fetchedSlot
    }
    val playlistLabel = iosText("플레이리스트에서 삭제", "Remove from playlist")
    val libraryLabel = iosText("보관함에서 삭제", "Remove from library")
    val libraryToken = menu?.takeIf { it.inLibrary == true }?.removeFromLibraryToken
    if (browseId != null && playlistSlot != null) {
        row(Icons.Rounded.PlaylistRemove, playlistLabel, !busy) { confirmation = RemovalKind.Playlist }
    }
    if (libraryToken != null) {
        row(Icons.Rounded.DeleteSweep, libraryLabel, !busy) { confirmation = RemovalKind.Library }
    }

    confirmation?.let { kind ->
        AlertDialog(
            onDismissRequest = { if (!busy) confirmation = null },
            title = { Text(if (kind == RemovalKind.Playlist) playlistLabel else libraryLabel) },
            text = { Text(song.title) },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val version = session
                    busy = true
                    scope.launch {
                        if (!IosAuth.signedIn.value || IosAuth.sessionVersion.value != version) {
                            busy = false
                            confirmation = null
                            return@launch
                        }
                        val result = when (kind) {
                            RemovalKind.Library -> libraryToken?.let { YtMusicRepository.setLibraryStatus(it) }
                            RemovalKind.Playlist -> if (browseId != null && playlistSlot != null) {
                                YtMusicRepository.removeFromPlaylist(browseId.removePrefix("VL"), listOf(playlistSlot to song.videoId))
                            } else null
                        }
                        busy = false
                        confirmation = null
                        if (IosAuth.sessionVersion.value == version) {
                            if (result?.isSuccess == true) {
                                onChanged()
                                onDismissMenu()
                            } else {
                                IosPlayerHost.showMessage(
                                    if (com.music.laya.data.settings.IosCustomization.language.value == "ko")
                                        "삭제하지 못했습니다. 다시 시도해 주세요."
                                    else "Couldn't remove this track. Try again.",
                                )
                            }
                        }
                    }
                }) { Text(iosText("삭제", "Remove")) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { confirmation = null }) { Text(iosText("취소", "Cancel")) }
            },
        )
    }
}
