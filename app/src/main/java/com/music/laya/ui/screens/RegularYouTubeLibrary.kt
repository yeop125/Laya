package com.music.laya.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.laya.data.innertube.RegularYouTube
import com.music.laya.data.model.*
import com.music.laya.ui.androidText
import com.music.laya.ui.components.MessageState
import kotlinx.coroutines.CancellationException

@Composable
internal fun RegularYouTubeLibrary(identity: String?, saved: List<ShelfItem>, padding: PaddingValues, onOpen: (ShelfItem) -> Unit) {
    var state by remember(identity) { mutableStateOf<UiState<List<ShelfItem>>>(UiState.Loading) }
    var retry by remember { mutableIntStateOf(0) }
    LaunchedEffect(identity, retry) {
        state = UiState.Loading
        state = try { UiState.Success(RegularYouTube.accountPlaylists { state = UiState.Success(it) }) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: Exception) { UiState.Error(failure.message.orEmpty()) }
    }
    val savedCards = saved.mapNotNull { item -> item.browseId?.let(RegularYouTube::directPlaylistId)
        ?.takeUnless { it == RegularYouTube.LIKED_MUSIC }?.let { item.copy(browseId = it) } }
    val cards = ((state as? UiState.Success)?.data.orEmpty() + savedCards).distinctBy { it.browseId }
    when {
        cards.isNotEmpty() -> LibraryGridPage(
            shelf = HomeShelf(androidText("YouTube 재생목록", "YouTube playlists"), cards),
            gridState = rememberLazyGridState(), onItemClick = onOpen, onItemLongPress = {}, contentPadding = padding,
        )
        state is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            MessageState((state as? UiState.Error)?.message ?: androidText("보관함이 비어 있어요", "Your library is empty"),
                actionLabel = androidText("다시 시도", "Retry"), onAction = { retry++ })
        }
    }
}
