package com.music.laya.ios

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.consumeWindowInsets
import com.music.laya.ui.components.GlassTabRail
import com.music.laya.ui.components.GlassMiniPlayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import com.music.laya.data.settings.ThemeMode
import com.music.laya.ui.components.SearchField
import com.music.laya.ui.components.VoiceSearchButton
import com.music.laya.sharedui.resources.search
import platform.UIKit.shortcutItems
import com.music.laya.sharedui.resources.search_hint
import com.music.laya.sharedui.resources.search_library_hint
import com.music.laya.sharedui.resources.search_addons_hint
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import com.music.laya.ui.components.MessageState
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.laya.data.YtMusicRepository
import com.music.laya.data.innertube.InnertubeParser
import com.music.laya.data.innertube.PlaybackTracker
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.snapshotFlow
import com.music.laya.data.model.HEADER_ART_PX
import com.music.laya.data.model.ROW_ART_PX
import com.music.laya.data.model.artworkAt
import com.music.laya.data.lyrics.LyricLine
import kotlinx.coroutines.flow.first
import com.music.laya.data.lyrics.LyricsPicks
import com.music.laya.data.lyrics.LyricsRepository
import com.music.laya.data.lyrics.LyricsSource
import com.music.laya.data.model.HomeShelf
import com.music.laya.data.model.LikeStatus
import com.music.laya.data.model.MoodGenreSection
import com.music.laya.data.model.EntityType
import com.music.laya.data.model.SearchFilter
import com.music.laya.data.model.SearchHistoryEntity
import com.music.laya.data.model.toSong
import com.music.laya.ui.screens.SegmentedControl
import com.music.laya.sharedui.resources.library
import com.music.laya.sharedui.resources.search_source_addons
import com.music.laya.sharedui.resources.search_regular_youtube_hint
import com.music.laya.sharedui.resources.search_source_youtube
import com.music.laya.sharedui.resources.search_source_yt_music
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.delay
import com.music.laya.data.model.SearchResult
import com.music.laya.data.model.ShelfItem
import com.music.laya.data.model.KeyedMix
import com.music.laya.data.model.Song
import kotlinx.coroutines.withContext
import com.music.laya.platform.ioDispatcher
import com.music.laya.data.model.UiState
import com.music.laya.ui.LyricsProviderState
import com.music.laya.ui.components.BottomTab
import com.music.laya.ui.components.GlassNavBar
import com.music.laya.ui.player.LocalMiniAutoMixArtwork
import com.music.laya.ui.player.rememberMiniAutoMixArtwork
import com.music.laya.ui.components.LocalAppBackdrop
import com.music.laya.ui.components.LocalLiquidGlassEnabled
import com.music.laya.ui.components.backdrop.backdrops.layerBackdrop
import com.music.laya.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.laya.ui.components.floatingtabbar.rememberFloatingTabBarScrollConnection
import com.music.laya.ui.player.LocalPlayerDock
import com.music.laya.ui.player.PLAYER_PULL_FLING_VELOCITY
import com.music.laya.ui.player.PLAYER_SCRIM_ALPHA
import com.music.laya.ui.player.PlayerDock
import com.music.laya.ui.player.PlayerSheetMotion
import com.music.laya.ui.player.PlayerSheetShape
import com.music.laya.ui.theme.LayaTheme
import com.music.laya.ui.utils.guardSheetFromContentTouches
import com.music.laya.ui.player.NowPlayingScreen
import com.music.laya.ui.player.QueueActions
import com.music.laya.ui.screens.DetailScreen
import com.music.laya.ui.screens.ExploreScreen
import com.music.laya.ui.screens.MixesScreen
import com.music.laya.ui.screens.MoodGenrePlaylistsScreen
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.key
import com.music.laya.data.model.BrowseType
import com.music.laya.data.model.DetailPage
import com.music.laya.data.model.MoodGenre
import com.music.laya.data.model.withoutRepeatsOf
import com.music.laya.data.settings.AppSettings
import com.music.laya.data.settings.IosPlaybackMode
import com.music.laya.data.settings.IosCustomization
import com.music.laya.data.settings.MusicVideoChoice
import com.music.laya.ui.screens.HomeScreen
import com.music.laya.ui.screens.LibraryGridPage
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import com.music.laya.ui.screens.LibraryScreen
import com.music.laya.ui.replay.cmp.LibraryReplayEntry
import com.music.laya.ui.replay.cmp.ReplayScreen
import com.music.laya.ui.replay.cmp.ReplayShareSheet
import com.music.laya.ui.replay.cmp.ReplayStories
import com.music.laya.ui.replay.cmp.ReplayStoryPage
import com.music.laya.ui.replay.cmp.cards
import com.music.laya.ui.replay.cmp.rememberReplayState
import com.music.laya.ui.share.LocalImageSharer
import com.music.laya.data.stats.ReplayPeriod
import com.music.laya.ui.screens.LibraryLink
import com.music.laya.ui.screens.SPOTIFY_BROWSE_ID
import com.music.laya.ui.screens.SpotifyLibraryScreen
import com.music.laya.data.model.isUnresolvedSpotify
import com.music.laya.data.spotify.SPOTIFY_PAGE_PREFIX
import com.music.laya.sharedui.resources.spotify
import com.music.laya.sharedui.resources.downloads
import com.music.laya.sharedui.resources.spotify_library_subtitle
import com.music.laya.sharedui.resources.spotify_logo
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Download
import org.jetbrains.compose.resources.stringResource
import com.music.laya.ui.screens.SearchScreen
import com.music.laya.ui.screens.EqualizerScreen
import com.music.laya.ui.screens.SettingsScreen
import com.music.laya.ui.screens.SourcesPage
import com.music.laya.ui.screens.ListenTogetherScreen
import com.music.laya.ui.screens.PartyPing
import com.music.laya.data.listentogether.JamInviteLink
import com.music.laya.data.sources.AddonSource
import com.music.laya.data.sources.SourceKind
import com.music.laya.data.sources.SourceRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Job
import com.music.laya.sharedui.resources.search_addons_none
import com.music.laya.ui.onboarding.OnboardingScreen
import androidx.compose.animation.EnterTransition
import androidx.compose.material.icons.rounded.Settings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import platform.Foundation.NSProcessInfo
import androidx.compose.material.icons.rounded.History
import com.music.laya.data.LikeState
import com.music.laya.data.model.LibraryPage
import com.music.laya.sharedui.resources.Res
import com.music.laya.sharedui.resources.recognize_title
import com.music.laya.sharedui.resources.radio
import com.music.laya.sharedui.resources.history_empty
import com.music.laya.sharedui.resources.history_removed
import com.music.laya.sharedui.resources.history_remove_failed
import com.music.laya.sharedui.resources.library_empty
import com.music.laya.sharedui.resources.retry
import com.music.laya.data.TrackLog
import com.music.laya.data.innertube.YouTubeMusicUnavailableException
import com.music.laya.data.settings.HomeLayoutPreferences
import com.music.laya.data.settings.HomeSection
import com.music.laya.data.stats.ListeningStats
import com.music.laya.ui.screens.HistoryScreen
import org.jetbrains.compose.resources.getString
import com.music.laya.sharedui.resources.artist_label
import com.music.laya.sharedui.resources.couldnt_find
import com.music.laya.sharedui.resources.downloaded_songs
import com.music.laya.sharedui.resources.listen_now
import com.music.laya.sharedui.resources.something_went_wrong

private fun ShelfItem.toSong() = videoId?.let {
    Song(it, title, InnertubeParser.artistFromSubtitle(subtitle), thumbnailUrl)
}

private fun List<ShelfItem>.songs() = mapNotNull { it.toSong() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayaIosApp(engine: AudioEngine, onStatusBarLight: (Boolean) -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val artistLabel = stringResource(Res.string.artist_label)
    val uriHandler = LocalUriHandler.current
    // The process singleton: a widget intent may have built it, queue restored, before any UI existed.
    val player = remember { IosPlayer.shared(engine) }
    var selectedTab by remember { mutableStateOf(IosTab.Home) }
    var nowPlayingOpen by remember { mutableStateOf(false) }
    // Pushed pages (one global stack; a tab tap clears it) and the long-press menu.
    var stack by remember { mutableStateOf(emptyList<IosPage>()) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    // The menu was opened on the account history page: it offers Remove from history.
    var menuFromHistory by remember { mutableStateOf(false) }
    LaunchedEffect(menuSong) { if (menuSong == null) menuFromHistory = false }
    val repeat by AppSettings.repeatMode.collectAsState()
    val shuffle by AppSettings.shuffleEnabled.collectAsState()
    val autoplay by AppSettings.autoplay.collectAsState()
    val playbackMode by IosCustomization.playbackMode.collectAsState()
    val regularYouTube = playbackMode.usesRegularYouTube
    val native = IosNative.host
    var proxyMode by remember(native) { mutableStateOf(native?.savedProxyMode() ?: IosAppProxyMode.Off) }
    val showDiscoveryTabs = !regularYouTube || proxyMode == IosAppProxyMode.ListsOnly
    val visibleTabs = remember(showDiscoveryTabs) {
        IosTab.entries.filter { showDiscoveryTabs || !it.isDiscovery }
    }
    val tab = selectedTab.takeIf { it in visibleTabs } ?: IosTab.Home
    LaunchedEffect(visibleTabs) {
        if (selectedTab !in visibleTabs) selectedTab = IosTab.Home
    }
    var showConnectionSetup by remember { mutableStateOf(false) }
    var proxyCrashNotice by remember { mutableStateOf(native?.takeProxyCrashNotice() == true) }
    var showWireGuardSheet by remember { mutableStateOf(false) }
    // The WireGuard screen can switch the connection on or off; read the saved mode again when it closes.
    androidx.compose.runtime.DisposableEffect(native) {
        val observer = platform.Foundation.NSNotificationCenter.defaultCenter.addObserverForName(
            "LayaProxySettingsClosed", null, platform.Foundation.NSOperationQueue.mainQueue,
        ) { _ -> native?.let { proxyMode = it.savedProxyMode() } }
        onDispose { platform.Foundation.NSNotificationCenter.defaultCenter.removeObserver(observer) }
    }
    DisposableEffect(native) {
        val center = platform.Foundation.NSNotificationCenter.defaultCenter
        val token = center.addObserverForName(
            platform.Foundation.NSUserDefaultsDidChangeNotification, null, platform.Foundation.NSOperationQueue.mainQueue,
        ) { proxyMode = native?.savedProxyMode() ?: IosAppProxyMode.Off }
        onDispose { center.removeObserver(token) }
    }
    var catalogProxyNotice by remember { mutableStateOf<IosCatalogProxyChange?>(null) }
    val onboardingComplete by AppSettings.onboardingComplete.collectAsState()
    var proxyWelcomeDone by remember { mutableStateOf(platform.Foundation.NSUserDefaults.standardUserDefaults.boolForKey("ios_proxy_welcome_done")) }
    LaunchedEffect(Unit) { IosLikedDownloads.install() }
    val swipeNext by AppSettings.swipeToPlayNext.collectAsState()
    val themeMode by AppSettings.themeMode.collectAsState()
    val systemFont by AppSettings.systemFont.collectAsState()
    val syncedLyrics by AppSettings.syncedLyrics.collectAsState()
    val lyricsSourceSet by AppSettings.lyricsSources.collectAsState()
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    // MainActivity's SystemBarIcons rule: dark glyphs only on the light theme, never over the player or the onboarding.
    val lightStatusIcons = darkTheme || nowPlayingOpen || !onboardingComplete
    LaunchedEffect(lightStatusIcons) { onStatusBarLight(lightStatusIcons) }
    val focusManager = LocalFocusManager.current
    val playerDock = remember { PlayerDock() }
    val sheetMotion = remember { PlayerSheetMotion(scope, playerDock, { nowPlayingOpen }, { nowPlayingOpen = it }) }
    fun playSelection(songs: List<Song>, at: Int, mixContinuation: String? = null) {
        if (com.music.laya.data.listentogether.ListenTogether.state.value.controlsLocked) return
        val page = (stack.lastOrNull() as? IosPage.Detail)?.page
        val entries = if (page?.type == BrowseType.PLAYLIST) songs.map {
            it.copy(playbackSource = page.title, playbackSourceId = page.browseId,
                playbackSourceType = com.music.laya.data.model.PlaybackSourceType.BROWSE)
        } else songs
        player.play(entries, at, mixContinuation)
        if (com.music.laya.data.settings.IosCustomization.openPlayer.value) sheetMotion.open()
    }
    /**
     * The song's radio (#29), as Android's startRadio: YouTube Music's related tracks after it. Loaded before the
     * player is touched, so a failed request leaves the queue that is playing alone. A track from another source
     * seeds the radio with its YouTube match.
     */
    fun startRadio(song: Song) {
        if (com.music.laya.data.listentogether.ListenTogether.state.value.controlsLocked) return
        scope.launch {
            val seed = com.music.laya.playback.youtubeSeedFor(song)
            val related = seed?.let { YtMusicRepository.radio(it).getOrNull() }.orEmpty()
                .filter { it.videoId != seed && it.videoId != song.videoId }
                .distinctBy { it.videoId }
            if (related.isEmpty()) {
                val ko = com.music.laya.data.settings.IosCustomization.language.value == "ko"
                IosPlayerHost.showMessage(if (ko) "라디오를 불러오지 못했습니다" else "Couldn't load the radio")
                return@launch
            }
            val queue = (listOf(song) + related).map {
                it.copy(radioName = song.title, playbackSource = song.title, playbackSourceId = song.videoId,
                    playbackSourceType = com.music.laya.data.model.PlaybackSourceType.SHARED_LINK)
            }
            player.play(queue, 0)
            if (com.music.laya.data.settings.IosCustomization.openPlayer.value) sheetMotion.open()
        }
    }
    sheetMotion.windowInfo = LocalWindowInfo.current
    sheetMotion.flingVelocity = with(LocalDensity.current) { PLAYER_PULL_FLING_VELOCITY.toPx() }
    val signedIn by IosAuth.signedIn.collectAsState()
    val account by IosAuth.account.collectAsState()
    val googleAccounts by IosAuth.accounts.collectAsState()
    val activeGoogleAccountId by IosAuth.activeAccountId.collectAsState()
    val homePlaylistProfile = googleAccounts.firstOrNull { signedIn && it.id == activeGoogleAccountId }
        ?.let { "${it.id}:${it.activeProfile?.id.orEmpty()}" }
    var showLogin by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    var loginGate by remember { mutableStateOf(false) }
    // The source being verified, and its row: closed without a session, the switch goes back off.
    var verifying by remember { mutableStateOf<Pair<com.music.laya.data.sources.lossless.LosslessProvider, String>?>(null) }
    // A Tidal / Qobuz row a lost session switched off, offered its check again at launch and on coming back (#72).
    var reverifying by remember { mutableStateOf<Pair<com.music.laya.data.sources.lossless.LosslessProvider, String>?>(null) }
    fun offerReverify() {
        if (!AppSettings.losslessAutoReverify.value || verifying != null || reverifying != null) return
        reverifying = com.music.laya.data.sources.LosslessSource.nextReverify()
    }
    LaunchedEffect(Unit) {
        // After the sessions have been read and checked at startup.
        kotlinx.coroutines.delay(1_500)
        offerReverify()
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val observer = platform.Foundation.NSNotificationCenter.defaultCenter.addObserverForName(
            platform.UIKit.UIApplicationDidBecomeActiveNotification, null, platform.Foundation.NSOperationQueue.mainQueue,
        ) { _ -> offerReverify() }
        onDispose { platform.Foundation.NSNotificationCenter.defaultCenter.removeObserver(observer) }
    }
    val spotifyConnected = AppSettings.spotifySpdcToken.collectAsState().value.isNotBlank()
    var showSpotifyLogin by remember { mutableStateOf(false) }
    var showSpotifyImport by remember { mutableStateOf(false) }
    var editingSignatureApi by remember { mutableStateOf(false) }
    var editingPartyServer by remember { mutableStateOf(false) }
    val invite by JamInviteLink.pending.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val message by IosPlayerHost.messages.collectAsState()
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); IosPlayerHost.messages.value = null }
    }

    // Home / Explore: same calls MainViewModel makes for the first page.
    var home by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    var explore by remember { mutableStateOf<UiState<List<MoodGenreSection>>>(UiState.Loading) }
    // Mirrors MainViewModel: core feed + supplements + signed-in Recents load in parallel and publish as they land.
    val homeShelves = remember { mutableListOf<HomeShelf>() }
    val homeSeen = remember { mutableSetOf<String>() }
    var homeContinuation by remember { mutableStateOf<String?>(null) }
    var homeMusicUnavailable by remember { mutableStateOf(false) }
    var homePaging by remember { mutableStateOf(false) }
    var homePending by remember { mutableIntStateOf(0) }
    var recentsLoading by remember { mutableStateOf(false) }
    // The launch logo holds until Home (and its Recents) has landed, so the app opens on a filled page.
    LaunchedEffect(home !is UiState.Loading && !recentsLoading, onboardingComplete) {
        if (!onboardingComplete || (home !is UiState.Loading && !recentsLoading)) IosSplashGate.ready.value = true
    }
    // Home's mood chips, as MainViewModel.selectHomeChip: the picked chip's feed loads beside Home's own.
    var homeChips by remember { mutableStateOf<List<MoodGenre>>(emptyList()) }
    var homeChip by remember { mutableStateOf<MoodGenre?>(null) }
    var homeChipShelves by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    var homeChipJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun publishHome(shelves: List<HomeShelf>, prepend: Boolean = false) {
        if (prepend) {
            val titles = shelves.map { it.title.lowercase() }.toSet()
            homeSeen += titles
            homeShelves.removeAll { it.title.lowercase() in titles }
            homeShelves.addAll(0, shelves)
        } else {
            val added = shelves.withoutRepeatsOf(homeShelves).filter { homeSeen.add(it.title.lowercase()) }
            if (added.isEmpty()) return
            homeShelves += added
        }
        home = UiState.Success(homeShelves.toList())
    }
    suspend fun loadHomeFeeds() = coroutineScope {
        homeShelves.clear(); homeSeen.clear(); homeContinuation = null; homePaging = false
        recentsLoading = signedIn
        homePending = 1 + YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.size
        launch {
            YtMusicRepository.home()
                .onSuccess {
                    homeMusicUnavailable = false
                    homeContinuation = it.continuation
                    homeChips = it.chips
                    publishHome(it.shelves)
                }
                .onFailure { failure ->
                    homeMusicUnavailable = failure is YouTubeMusicUnavailableException
                    if (homeMusicUnavailable && IosNative.host?.regularYouTubeLibraryDirect() == true) {
                        val recents = ListeningStats.recentTracks(20).map {
                            ShelfItem(it.title, it.artist, it.art, videoId = it.id, browseId = null)
                        }
                        if (recents.isNotEmpty()) publishHome(listOf(HomeShelf("Recents", recents)), prepend = true)
                        val layout = HomeLayoutPreferences.layout.value
                        val showPins = layout.isVisible(HomeSection.MY_PLAYLIST.id, homePlaylistProfile)
                        if (homeShelves.isNotEmpty() || showPins) {
                            home = UiState.Success(homeShelves.toList())
                        } else home = UiState.Error(friendly(failure))
                    } else if (home !is UiState.Success || homeShelves.isEmpty()) {
                        home = UiState.Error(friendly(failure))
                    }
                }
            homePending--
        }
        if (signedIn) launch {
            YtMusicRepository.homeRecentlyPlayed().onSuccess { shelf -> shelf?.let { publishHome(listOf(it), prepend = true) } }
            recentsLoading = false
        }
        YtMusicRepository.HOME_SUPPLEMENT_BROWSE_IDS.forEach { id ->
            launch {
                YtMusicRepository.homeSupplement(id).onSuccess { publishHome(it) }
                homePending--
            }
        }
    }
    suspend fun loadHome() {
        loadHomeFeeds()
        // Every request has answered and none added a shelf (an empty feed returns before setting it): Home is empty,
        // not loading. Left as Loading, the skeleton never ended and My Playlist, which needs no request, never showed.
        if (home is UiState.Loading) home = UiState.Success(homeShelves.toList())
    }
    fun loadMoreHome() {
        val token = homeContinuation ?: return
        if (homePaging) return
        homePaging = true
        scope.launch {
            YtMusicRepository.moreHome(token).onSuccess { feed ->
                val before = homeShelves.size
                publishHome(feed.shelves)
                // A page with nothing new means the feed looped back on itself; treat as exhausted.
                homeContinuation = feed.continuation.takeIf { homeShelves.size > before }
            }
            homePaging = false
        }
    }
    suspend fun loadExplore() = coroutineScope {
        explore = YtMusicRepository.moodAndGenres().fold({ UiState.Success(it) }, { UiState.Error(friendly(it)) })
        // Category buttons carry no art; resolve it 4 at a time from the shelves they open (as MainViewModel does).
        val limiter = Semaphore(4)
        (explore as? UiState.Success)?.data?.flatMap { it.items }?.forEach { item ->
            launch {
                val art = limiter.withPermit { YtMusicRepository.moodGenreArtwork(item.browseId, item.params).getOrNull() }
                    ?.takeIf { it.isNotEmpty() } ?: return@launch
                val current = (explore as? UiState.Success)?.data ?: return@launch
                explore = UiState.Success(YtMusicRepository.withMoodGenreArtwork(current, item, art))
            }
        }
    }
    LaunchedEffect(Unit) { loadHome() }
    LaunchedEffect(showDiscoveryTabs) {
        if (showDiscoveryTabs && explore !is UiState.Success) loadExplore()
    }
    // Recents is the account's history: each play YouTube registers makes it stale (MainViewModel's homeStale).
    LaunchedEffect(Unit) {
        PlaybackTracker.registeredPlays.drop(1).collect {
            if (signedIn) YtMusicRepository.homeRecentlyPlayed().onSuccess { shelf -> shelf?.let { publishHome(listOf(it), prepend = true) } }
        }
    }

    // Library: same calls MainViewModel.fetchLibrary makes (liked songs beyond page one are synced into LikeState).
    var library by remember { mutableStateOf<UiState<LibraryPage>>(UiState.Loading) }
    var libraryRefreshing by remember { mutableStateOf(false) }
    var homeRefreshing by remember { mutableStateOf(false) }
    suspend fun loadLibrary() {
        library = YtMusicRepository.library().fold(
            onSuccess = { page ->
                page.likedContinuation?.let { token ->
                    scope.launch { YtMusicRepository.syncLikedMusic(token) { YtMusicRepository.moreSongs(it).getOrNull() } }
                }
                if (page.isEmpty) UiState.Error(getString(Res.string.library_empty)) else UiState.Success(page.copy(likedContinuation = null))
            },
            onFailure = { UiState.Error(friendly(it)) },
        )
    }
    val sessionVersion by IosAuth.sessionVersion.collectAsState()
    // Whether a playlist is the account's own, known before its menu opens, so "Remove from playlist" shows at once.
    val playlistOwnership = remember(sessionVersion) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val playingPlaylist = player.song?.playbackSourceId?.takeIf { it.startsWith("VL") }
    LaunchedEffect(playingPlaylist, signedIn, sessionVersion) {
        val browseId = playingPlaylist ?: return@LaunchedEffect
        if (!signedIn || browseId in playlistOwnership) return@LaunchedEffect
        val session = sessionVersion
        val owned = YtMusicRepository.playlistOwned(browseId).getOrNull()
        if (owned != null && session == IosAuth.sessionVersion.value && browseId !in playlistOwnership) {
            playlistOwnership[browseId] = owned
        }
    }
    suspend fun loadDetailWithOwnership(page: DetailPage): DetailPage {
        val session = sessionVersion
        return loadDetail(page) { owned ->
            if (IosAuth.sessionVersion.value == session) playlistOwnership[page.browseId] = owned
        }
    }
    // Radio: the signed-in "Mixed for you" cards, fetched the first time the tab opens
    // and again for a different account (MainViewModel's onMixesShown).
    var mixes by remember { mutableStateOf<UiState<List<KeyedMix>>>(UiState.Loading) }
    var mixesRefreshing by remember { mutableStateOf(false) }
    suspend fun loadMixes() {
        mixes = YtMusicRepository.mixedForYouKeyed().fold({ UiState.Success(it) }, { UiState.Error(friendly(it)) })
    }
    var mixesLoadedFor by remember { mutableStateOf<Int?>(null) }
    // Signed out, Radio's stations come from the moods instead (YtMusicRepository.moodStations).
    var moodStations by remember { mutableStateOf<UiState<List<HomeShelf>>>(UiState.Loading) }
    LaunchedEffect(tab == IosTab.Radio, signedIn) {
        if (tab != IosTab.Radio || signedIn || moodStations is UiState.Success) return@LaunchedEffect
        moodStations = UiState.Loading
        moodStations = YtMusicRepository.moodStations().fold({ UiState.Success(it) }, { UiState.Error(friendly(it)) })
    }
    LaunchedEffect(tab == IosTab.Radio, signedIn, sessionVersion) {
        if (!signedIn) mixesLoadedFor = null
        else if (tab == IosTab.Radio && mixesLoadedFor != sessionVersion) {
            mixesLoadedFor = sessionVersion
            mixes = UiState.Loading
            loadMixes()
        }
    }
    // Keyed on the identity too: switching account or profile keeps signedIn true but changes whose library this is.
    LaunchedEffect(signedIn, sessionVersion) {
        stack = stack.filterNot { page ->
            page is IosPage.YouTubePlaylists || (page is IosPage.Detail &&
                (IosRegularYouTube.isLibraryPlaylist(page.page.browseId) || page.page.browseId == YtMusicRepository.LIKED_MUSIC)) ||
                (!signedIn && (page is IosPage.Account || page is IosPage.History))
        }
        library = UiState.Loading
        if (signedIn) { loadLibrary(); loadHome() }
    }
    /** As MainViewModel.removeFromHistory: the row goes at once and comes back if YouTube refuses. */
    fun removeFromHistory(songs: List<Song>) {
        val page = stack.lastOrNull { it is IosPage.History } as? IosPage.History ?: return
        val ids = songs.mapTo(HashSet()) { it.videoId }
        val shown = (page.songs as? UiState.Success)?.data ?: return
        val left = shown.filterNot { it.videoId in ids }
        scope.launch {
            val emptied = UiState.Error(getString(Res.string.history_empty))
            stack = stack.map { if (it === page) IosPage.History(if (left.isEmpty()) emptied else UiState.Success(left)) else it }
            val removed = YtMusicRepository.removeFromHistory(ids).isSuccess
            if (!removed) stack = stack.map { if (it is IosPage.History) page else it }
            IosPlayerHost.messages.value =
                getString(if (removed) Res.string.history_removed else Res.string.history_remove_failed)
        }
    }
    fun openHistory() {
        // The last fetch shows at once; the fresh one replaces it.
        val cached = YtMusicRepository.cachedHistory()?.takeIf { it.isNotEmpty() }
        val loading = IosPage.History(cached?.let { UiState.Success(it) } ?: UiState.Loading)
        stack = stack + loading
        scope.launch {
            val songs = YtMusicRepository.history().fold(
                { if (it.isEmpty()) UiState.Error(getString(Res.string.history_empty)) else UiState.Success(it) },
                { if (cached != null) UiState.Success(cached) else UiState.Error(friendly(it)) },
            )
            stack = stack.map { if (it === loading) IosPage.History(songs) else it }
        }
    }

    // Likes: optimistic via LikeState, rolled back if YouTube refuses (MainViewModel.setLike).
    val likes by LikeState.overrides.collectAsState()
    fun isLiked(id: String) = likes[id] == LikeStatus.LIKE
    fun toggleLike(id: String) {
        val previous = likes[id] ?: LikeStatus.INDIFFERENT
        val next = if (previous == LikeStatus.LIKE) LikeStatus.INDIFFERENT else LikeStatus.LIKE
        LikeState.set(id, next)
        scope.launch {
            val session = IosAuth.sessionVersion.value
            YtMusicRepository.rate(id, next).onSuccess {
                if (next == LikeStatus.LIKE && session == IosAuth.sessionVersion.value) {
                    val likedSong = player.song?.takeIf { it.videoId == id } ?: menuSong?.takeIf { it.videoId == id }
                        ?: YtMusicRepository.trackLinks(id).getOrNull()
                    if (session == IosAuth.sessionVersion.value) likedSong?.let(IosLikedDownloads::liked)
                }
            }.onFailure { if (session == IosAuth.sessionVersion.value) LikeState.set(id, previous) }
        }
    }
    fun isDisliked(id: String) = likes[id] == LikeStatus.DISLIKE
    fun toggleDislike(id: String) {
        val previous = likes[id] ?: LikeStatus.INDIFFERENT
        val next = if (previous == LikeStatus.DISLIKE) LikeStatus.INDIFFERENT else LikeStatus.DISLIKE
        LikeState.set(id, next)
        scope.launch { YtMusicRepository.rate(id, next).onFailure { LikeState.set(id, previous) } }
        // Android skips ahead when the playing track is the one just disliked.
        if (next == LikeStatus.DISLIKE && player.song?.videoId == id) player.next()
    }

    // Home-screen widgets (IosWidgets), as Android's publishWidgetState and LikedWidgetSongs: what they draw, and
    // their buttons and links, which run here.
    LaunchedEffect(player) {
        snapshotFlow {
            val song = player.song
            WidgetState(
                song?.videoId, song?.title.orEmpty(), song?.artist.orEmpty(), song?.artworkAt(HEADER_ART_PX) ?: song?.thumbnailUrl,
                // What was asked for, not whether audio is out yet: a tap flips the glyph at once (playWhenReady).
                isPlaying = player.isPlaying || player.isLoading,
                hasPrevious = player.hasPrevious, hasNext = player.hasNext,
                isLiked = song != null && isLiked(song.videoId),
                canLike = signedIn && song != null && song.localUri == null,
                shuffleEnabled = shuffle,
            )
        }.distinctUntilChanged().collect { IosWidgets.publish(it) }
    }
    // The lock screen's Like / Favorite, under the widget's rule plus: not a download, not an addon's track —
    // neither has a YouTube rating to set.
    val downloaded by IosDownloads.savedIds.collectAsState()
    fun canLikeOnLockScreen(song: Song?) = signedIn && song != null && song.localUri == null &&
        song.videoId !in downloaded && SourceRegistry.parseTrackKey(song.videoId) == null
    // The colour background behind every page follows the playing song's artwork.
    LaunchedEffect(player.song?.thumbnailUrl) {
        com.music.laya.ui.theme.AmbientArtwork.url.value =
            player.song?.thumbnailUrl.artworkAt(com.music.laya.data.model.ROW_ART_PX)
    }
    LaunchedEffect(player) {
        player.onRemoteLike = { player.song?.takeIf(::canLikeOnLockScreen)?.let { toggleLike(it.videoId) } }
        snapshotFlow { player.song.let { canLikeOnLockScreen(it) to (it != null && isLiked(it.videoId)) } }
            .distinctUntilChanged()
            .collect { (available, liked) -> player.setLockScreenLike(available, liked) }
    }
    LaunchedEffect(Unit) {
        // Only once the library has an answer: signed out is empty, still loading leaves the last row up.
        snapshotFlow { if (!signedIn) emptyList() else (library as? UiState.Success)?.data?.likedSongs?.take(5) }
            .filterNotNull().distinctUntilChanged().collect { songs ->
                IosWidgets.host?.publishLiked(songs.map { it.videoId }, songs.map { it.title }, songs.map { it.artworkAt(ROW_ART_PX) ?: it.thumbnailUrl.orEmpty() })
            }
    }
    // The app icon's long-press menu (Home Screen quick actions), re-titled when the language changes.
    val searchTitle = stringResource(Res.string.search)
    val recognizeTitle = stringResource(Res.string.recognize_title)
    LaunchedEffect(searchTitle, recognizeTitle) {
        platform.UIKit.UIApplication.sharedApplication.shortcutItems = listOf(
            "search" to (searchTitle to "magnifyingglass"),
            "recognize" to (recognizeTitle to "music.mic"),
        ).map { (type, label) ->
            platform.UIKit.UIApplicationShortcutItem(
                type = type,
                localizedTitle = label.first,
                localizedSubtitle = null,
                icon = platform.UIKit.UIApplicationShortcutIcon.iconWithSystemImageName(label.second),
                userInfo = null,
            )
        }
    }
    LaunchedEffect(Unit) {
        RecognitionNotifier.install()
        IosWidgets.ready = true
        try {
            IosWidgets.commands.collect { command ->
                when {
                    command == "toggle" -> player.togglePlayPause()
                    command == "next" -> player.next()
                    command == "previous" -> player.previous()
                    command == "like" -> player.song?.takeIf { signedIn && it.localUri == null }?.let { toggleLike(it.videoId) }
                    command == "shuffle" -> player.setShuffle(!AppSettings.shuffleEnabled.value)
                    command == "open" -> if (player.song != null) nowPlayingOpen = true
                    // The app icon's quick action.
                    command == "search" -> {
                        nowPlayingOpen = false
                        stack = emptyList()
                        selectedTab = IosTab.Search
                    }
                    // The Control Center control / Shortcuts action: straight to listening.
                    command == "recognize" -> {
                        nowPlayingOpen = false
                        if (stack.lastOrNull() != IosPage.Recognize) stack = stack + IosPage.Recognize
                        com.music.laya.data.recognition.MusicRecognizer.start()
                    }
                    // A recognition result's notification: the page, where the song and history are.
                    command == "recognize_open" -> {
                        nowPlayingOpen = false
                        if (stack.lastOrNull() != IosPage.Recognize) stack = stack + IosPage.Recognize
                    }
                    command.startsWith("play:") -> {
                        val id = command.removePrefix("play:")
                        (library as? UiState.Success)?.data?.likedSongs?.firstOrNull { it.videoId == id }?.let {
                            player.play(listOf(it), 0)
                            nowPlayingOpen = true
                        }
                    }
                }
            }
        } finally {
            IosWidgets.ready = false
        }
    }
    var playlistTarget by remember { mutableStateOf<Song?>(null) }
    var queuePlaylistSongs by remember { mutableStateOf<List<Song>?>(null) }
    var infoTarget by remember { mutableStateOf<Song?>(null) }
    var sleepPicker by remember { mutableStateOf(false) }
    var testSheet by remember { mutableStateOf<String?>(null) } // only set by the LAYA_OPEN=player-output|pipeline hook
    // Replay (Android's MainActivity): the page is a route, the stories and the share sheet draw over everything.
    var replayLandingPage by remember { mutableStateOf(ReplayStoryPage.INTRO) }
    var replayStory by remember { mutableStateOf<ReplayStoryPage?>(null) }
    var showReplayShare by remember { mutableStateOf(false) }
    var replaySharePage by remember { mutableStateOf<ReplayStoryPage?>(null) }
    // The audio/video switch, as the phone's: the playing track's other cut — its music video or its
    // audio-only release — looked up as it starts, and swapped in at the playhead. Pairs a switch has
    // made are remembered, so the way back needs no second lookup. Never in a party: everyone in one
    // hears the same cut.
    val versionPairs = remember { mutableMapOf<String, Song>() }
    var alternateVersion by remember { mutableStateOf<Pair<String, Song>?>(null) }
    // Videos the listener switched to. The switch replaces the queue entry, so coming back to that
    // track later — next, then previous — finds the video: it starts as music again. The one switched
    // to just now is [MusicVideoChoice.watching], playing on, picture up, until the track changes.
    val switchedToVideo = remember { mutableSetOf<String>() }
    val inParty = com.music.laya.data.listentogether.ListenTogether.state.collectAsState().value.inParty
    LaunchedEffect(player.song?.videoId, player.song?.isRegularYouTube, inParty, regularYouTube) {
        val song = player.song
        alternateVersion = null
        MusicVideoChoice.onTrackChanged(song?.videoId.takeUnless { regularYouTube })
        // A saved song still offers its music video, streamed; a saved video is never swapped away
        // from the file for a stream of its audio.
        if (song == null || song.isRegularYouTube || regularYouTube || inParty || (song.localUri != null && song.isVideo)) return@LaunchedEffect
        val other = versionPairs[song.videoId] ?: withContext(ioDispatcher) {
            runCatching {
                if (song.isVideo) YtMusicRepository.resolveAudio(song).takeIf { it.videoId != song.videoId }
                else YtMusicRepository.resolveVideo(song)?.takeIf { it.videoId != song.videoId && IosMusicVideo.manifest(it.videoId) != null }
            }.getOrNull()
        }
        if (other != null && player.song?.videoId == song.videoId) {
            alternateVersion = song.videoId to other
            // "Prefer music-only version" plays every video as its audio release; without it, only a
            // video the listener switched to earlier goes back to music when it comes round again.
            val toMusic = AppSettings.preferMusicOnly.value || song.videoId in switchedToVideo
            if (song.isVideo && !other.isVideo && toMusic && MusicVideoChoice.watching.value != song.videoId) {
                player.swapVersion(other) { swapped ->
                    if (swapped) {
                        versionPairs[other.videoId] = song
                        versionPairs[song.videoId] = other
                    }
                }
            }
        }
    }
    val toggleVersion: (() -> Unit)? = alternateVersion
        ?.takeIf { (id, _) -> id == player.song?.videoId && player.song?.isRegularYouTube == false && !regularYouTube }
        ?.let { (_, other) ->
            {
                val from = player.song
                if (other.isVideo) {
                    switchedToVideo += other.videoId
                    MusicVideoChoice.watching.value = other.videoId
                }
                if (from != null) player.swapVersion(other) { swapped ->
                    if (swapped) {
                        versionPairs[other.videoId] = from
                        versionPairs[from.videoId] = other
                    }
                }
            }
        }

    // A track's own rating comes from its menu data; the playing track and the long-pressed one are looked up.
    LaunchedEffect(player.song?.videoId, player.song?.isRegularYouTube, signedIn) {
        val id = player.song?.takeUnless { it.isRegularYouTube }?.videoId ?: return@LaunchedEffect
        if (signedIn) YtMusicRepository.songMenu(id).getOrNull()?.let { LikeState.rememberStated(id, it.likeStatus) }
    }
    LaunchedEffect(menuSong?.videoId, menuSong?.isRegularYouTube, signedIn) {
        val id = menuSong?.takeUnless { it.isRegularYouTube }?.videoId ?: return@LaunchedEffect
        if (signedIn) YtMusicRepository.songMenu(id).getOrNull()?.let { LikeState.rememberStated(id, it.likeStatus) }
    }

    fun openDetail(id: String, title: String, subtitle: String = "", thumb: String? = null, type: BrowseType = BrowseType.OTHER) {
        val base = loadingPage(id, title, subtitle, thumb, type)
        val opening = IosPage.Detail(base)
        stack = stack + opening
        val likes = id == IosRegularYouTube.LIKED_MUSIC || id == YtMusicRepository.LIKED_MUSIC
        if (likes || IosRegularYouTube.isLibraryPlaylist(id)) {
            val session = IosAuth.sessionVersion.value
            scope.launch {
                fun update(songs: UiState<List<Song>>) {
                    opening.page = opening.page.copy(songs = songs)
                }
                val songs = mutableListOf<Song>()
                val knownMusic = mutableSetOf<String>()
                // The same song liked on both sides comes back under two IDs (the catalogue track and a video):
                // shown once, keyed by its cleaned title and artist.
                val knownSongs = mutableSetOf<String>()
                fun songKey(song: Song): String {
                    fun squash(value: String) = value.lowercase().removeSuffix(" - topic").filter(Char::isLetterOrDigit)
                    return squash(song.title) + "|" + squash(song.artist.substringBefore(',').substringBefore('&'))
                }
                fun stillOpen() = IosAuth.sessionVersion.value == session && opening in stack
                suspend fun loadPages(fetch: suspend (String?) -> IosRegularYouTube.LibraryTracks): Int {
                    val seen = mutableSetOf<String>()
                    var token: String? = null
                    var received = 0
                    do {
                        if (!stillOpen()) break
                        val next = fetch(token)
                        if (!stillOpen()) break
                        received += next.received
                        val added = if (likes) next.songs.filter { knownMusic.add(it.videoId) && knownSongs.add(songKey(it)) } else next.songs
                        songs += added
                        if (added.isNotEmpty()) update(UiState.Success(songs.toList()))
                        token = next.next?.takeIf(seen::add)
                    } while (token != null)
                    return received
                }
                suspend fun tryLikes(source: String, fetch: suspend (String?) -> IosRegularYouTube.LibraryTracks): Result<Int> = try {
                    val before = songs.size
                    val received = loadPages(fetch)
                    TrackLog.d("Laya", "$source likes: received=$received added=${songs.size - before} total=${songs.size}")
                    Result.success(received)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    TrackLog.w("Laya", "$source likes could not load (${failure::class.simpleName})")
                    Result.failure(failure)
                }
                try {
                    if (!likes) {
                        val account = IosRegularYouTube.libraryAccount()
                        loadPages { IosRegularYouTube.accountPlaylistTracks(account, id, it, knownMusic) }
                        if (stillOpen() && songs.isEmpty()) update(UiState.Error(getString(Res.string.library_empty)))
                        return@launch
                    }

                    // Read the account's Music library through the catalog route. The regular website
                    // can return a subset even when its music-only playlist is nonempty.
                    val music = if (stillOpen() && signedIn) tryLikes("YouTube Music catalog") { token ->
                        val directPlayback = id == IosRegularYouTube.LIKED_MUSIC &&
                            IosNative.host?.regularYouTubeLibraryDirect() == true
                        val result = (if (token == null) YtMusicRepository.browseSongs(YtMusicRepository.LIKED_MUSIC)
                            else YtMusicRepository.moreSongs(token)).getOrThrow()
                        IosRegularYouTube.LibraryTracks(
                            result.songs.map { if (directPlayback) it.copy(isRegularYouTube = true) else it },
                            result.continuation,
                        )
                    } else null
                    if (!stillOpen()) return@launch

                    val account = try {
                        IosRegularYouTube.libraryAccount()
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        TrackLog.w("Laya", "Regular YouTube likes session unavailable (${failure::class.simpleName})")
                        null
                    }
                    val general = if (account != null && stillOpen()) {
                        val musicOnly = tryLikes("Regular YouTube music-only") { IosRegularYouTube.accountMusicLikes(account, it) }
                        // The liked music list (LM) is the list itself, as YouTube Music shows it. Every liked video
                        // (LL) is read only when LM came back with next to nothing: checking each one for music took
                        // a request per video, over a thousand for a long like history, to find a handful of songs.
                        if (stillOpen() && songs.size <= 1) {
                            tryLikes("Regular YouTube videos") {
                                IosRegularYouTube.accountPlaylistTracks(account, IosRegularYouTube.LIKED_MUSIC, it, knownMusic.toSet())
                            }
                        } else musicOnly
                    } else null

                    if (stillOpen() && songs.isEmpty()) {
                        val ko = IosCustomization.language.value == "ko"
                        val message = when {
                            (general?.getOrNull() ?: 0) > 0 -> if (ko)
                                "좋아요 목록은 불러왔지만 음악으로 확인할 수 있는 곡이 없어요."
                            else "Liked videos loaded, but none could be verified as music."
                            music?.exceptionOrNull() is YouTubeMusicUnavailableException -> if (ko)
                                "현재 연결에서는 YouTube Music 좋아요를 불러올 수 없고, 일반 YouTube에서도 좋아요한 음악을 찾지 못했어요."
                            else "Your current connection could not load YouTube Music likes, and no liked music was found on regular YouTube."
                            music?.isFailure == true && general?.isSuccess != true -> if (ko)
                                "좋아요 목록을 불러오지 못했어요. 잠시 후 다시 열어 주세요."
                            else "Couldn't load your likes. Reopen the list to try again."
                            else -> if (ko) "이 계정에서 좋아요 표시한 음악을 찾지 못했어요."
                            else "No liked music was found for this account."
                        }
                        update(UiState.Error(message))
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (stillOpen() && songs.isEmpty()) update(UiState.Error(friendly(failure)))
                }
            }
            return
        }
        if (id.startsWith(SPOTIFY_PAGE_PREFIX)) {
            scope.launch {
                loadSpotifyPage(id) { change ->
                    val open = stack.any { it is IosPage.Detail && it.page.browseId == id }
                    if (open) stack = stack.map { if (it is IosPage.Detail && it.page.browseId == id) IosPage.Detail(change(it.page)) else it }
                    open
                }
            }
            return
        }
        scope.launch {
            val loaded = loadDetailWithOwnership(base)
            stack = stack.map { if (it is IosPage.Detail && it.page === base) IosPage.Detail(loaded) else it }
            if (YtMusicRepository.isRadioMix(id)) return@launch
            val seen = HashSet<String>()
            var next = loaded.continuation
            while (next != null && seen.add(next)) {
                val more = YtMusicRepository.moreSongs(next).getOrNull() ?: break
                var progressed = false
                stack = stack.map { p ->
                    val cur = (p as? IosPage.Detail)?.page
                    val songs = (cur?.songs as? UiState.Success<List<Song>>)?.data
                    if (cur == null || cur.browseId != base.browseId || songs == null) return@map p
                    val known = songs.mapTo(HashSet()) { it.videoId }
                    val added = more.songs.filter { known.add(it.videoId) }
                    if (added.isEmpty()) return@map p
                    progressed = true
                    IosPage.Detail(cur.copy(songs = UiState.Success(songs + added), continuation = more.continuation))
                }
                if (!progressed) break
                next = more.continuation
            }
        }
    }
    fun openMood(item: MoodGenre) {
        val loading = IosPage.Mood(item, UiState.Loading)
        stack = stack + loading
        scope.launch {
            val shelves = loadMood(item)
            stack = stack.map { if (it === loading) IosPage.Mood(item, shelves) else it }
        }
    }
    fun openShelfItem(item: ShelfItem) {
        item.browseId?.let {
            val type = if (IosRegularYouTube.isLibraryPlaylist(it)) BrowseType.PLAYLIST else BrowseType.OTHER
            openDetail(it, item.title, item.subtitle, item.thumbnailUrl, type)
        }
    }
    fun openLibraryPlaylist(item: ShelfItem) {
        val directId = if (signedIn && (regularYouTube || homeMusicUnavailable) &&
            IosNative.host?.regularYouTubeLibraryDirect() == true
        ) item.browseId?.let(IosRegularYouTube::directPlaylistId) else null
        openShelfItem(if (directId == null) item else item.copy(browseId = directId))
    }
    fun swipe(song: Song) = if (swipeNext) player.playNext(song) else player.addToQueue(song)

    // Search
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(SearchFilter.ALL) }
    var results by remember { mutableStateOf<UiState<List<SearchResult>>?>(null) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var typeahead by remember { mutableStateOf<List<SearchResult>>(emptyList()) }
    var searchSubmitted by remember { mutableStateOf(false) }
    // 0 YouTube Music, 1 Library, 2 Addons, 3 YouTube.
    var searchSourceOverride by rememberSaveable(regularYouTube) { mutableStateOf<Int?>(null) }
    val searchSource = searchSourceOverride ?: if (regularYouTube) 3 else 0
    var regularResults by remember { mutableStateOf<UiState<List<SearchResult>>?>(null) }
    var regularJob by remember { mutableStateOf<Job?>(null) }
    var regularSearchCount by remember { mutableIntStateOf(0) }
    fun searchRegularYouTube() {
        val term = query.trim()
        if (term.isBlank()) return
        searchSubmitted = true
        suggestions = emptyList()
        typeahead = emptyList()
        regularJob?.cancel()
        regularResults = UiState.Loading
        regularSearchCount++
        regularJob = scope.launch {
            try {
                regularResults = UiState.Success(IosRegularYouTube.search(term))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                regularResults = UiState.Error(friendly(failure))
            }
        }
    }
    var addonResults by remember { mutableStateOf<UiState<List<Song>>?>(null) }
    var addonJob by remember { mutableStateOf<Job?>(null) }
    val addonHistory by IosSearchHistory.addonRecent.collectAsState()
    val noAddons = stringResource(Res.string.search_addons_none)
    /** Asks every enabled addon in parallel; a slow or failing one costs only its own rows (Android's runAddonSearch). */
    fun searchAddons() {
        val q = query.trim()
        if (q.isEmpty()) return
        searchSubmitted = true
        suggestions = emptyList(); typeahead = emptyList()
        IosSearchHistory.recordAddon(q)
        addonJob?.cancel()
        val addons = SourceRegistry.searchableCatalogues()
        if (addons.isEmpty()) { addonResults = UiState.Error(noAddons); return }
        addonResults = UiState.Loading
        addonJob = scope.launch {
            val perAddon = coroutineScope {
                addons.map { addon ->
                    async { withTimeoutOrNull(12_000) { runCatching { addon.search(q, limit = 20) }.getOrDefault(emptyList()) } ?: emptyList() }
                }.map { it.await() }
            }
            // Round-robin, so no single catalogue buries the others; the same recording once (CatalogueResults).
            addonResults = UiState.Success(com.music.laya.data.sources.CatalogueResults.merge(perAddon))
        }
    }
    var searchContinuation by remember { mutableStateOf<String?>(null) }
    var searchLoadingMore by remember { mutableStateOf(false) }
    val searchHistory by IosSearchHistory.recent.collectAsState()
    suspend fun search(anonymous: Boolean = true) {
        if (query.isBlank()) return
        searchSubmitted = true
        suggestions = emptyList(); typeahead = emptyList()
        searchContinuation = null
        results = UiState.Loading
        results = YtMusicRepository.searchPage(query, filter, anonymous).fold(
            { searchContinuation = it.continuation; UiState.Success(it.rows) },
            { UiState.Error(friendly(it)) },
        )
    }
    fun onQueryChange(value: String) {
        if (value != query) {
            regularJob?.cancel()
            regularResults = null
        }
        query = value
        searchSubmitted = false
        if (value.isBlank()) { suggestions = emptyList(); typeahead = emptyList(); results = null; addonJob?.cancel(); addonResults = null }
    }
    fun searchFor(term: String) { query = term; scope.launch { search() } }
    fun submitSearch() {
        when (searchSource) {
            0 -> scope.launch { search(anonymous = false) }
            2 -> searchAddons()
            3 -> searchRegularYouTube()
        }
    }
    // Typing: completions (led by the raw text) and live media, debounced; cancelled by the next keystroke or a submit.
    LaunchedEffect(query, searchSubmitted, searchSource) {
        if (searchSubmitted || searchSource != 0 || query.isBlank()) return@LaunchedEffect
        delay(200)
        val input = query
        coroutineScope {
            launch {
                YtMusicRepository.searchSuggestions(input).getOrNull()?.let { fetched ->
                    if (!searchSubmitted && query == input) {
                        suggestions = listOf(input) + fetched.filterNot { it.equals(input, ignoreCase = true) }
                    }
                }
            }
            launch {
                YtMusicRepository.searchTypeahead(input).getOrNull()?.let { page ->
                    if (!searchSubmitted && query == input) typeahead = page.rows.take(4)
                }
            }
        }
    }
    fun loadMoreSearch() {
        val token = searchContinuation ?: return
        if (searchLoadingMore) return
        searchLoadingMore = true
        scope.launch {
            val f = filter
            YtMusicRepository.searchContinuation(token, f).onSuccess { page ->
                if (f == filter) {
                    val current = (results as? UiState.Success)?.data.orEmpty()
                    results = UiState.Success(current + page.rows)
                    searchContinuation = page.continuation
                }
            }
            searchLoadingMore = false
        }
    }
    fun recordSong(song: Song) = IosSearchHistory.record(
        SearchHistoryEntity(song.videoId, song.title, song.artist, song.thumbnailUrl, EntityType.TRACK),
    )

    // Android's player backfill: a track started from a feed or the queue rarely knows its album and artist pages, so
    // ask once the player is up. The credits and the menu's Open album / Open artist rows go nowhere without them.
    var links by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(player.song?.videoId, player.song?.isRegularYouTube, nowPlayingOpen, regularYouTube) {
        links = null
        val current = player.song?.takeUnless { it.isRegularYouTube } ?: return@LaunchedEffect
        if (nowPlayingOpen && !regularYouTube && current.needsLinks()) links = YtMusicRepository.trackLinks(current.videoId).getOrNull()
    }
    // Lyrics for the playing song, once its duration is known.
    val song = remember(player.song, links, regularYouTube) {
        player.song?.withLinks(links)?.let { if (regularYouTube && it.isVideo) it.copy(isVideo = false) else it }
    }
    fun openSongArtist(track: Song, id: String?, name: String, fromPlayer: Boolean = false) {
        val known = id ?: track.artistId?.takeIf { name == track.artist }
        if (track.isRegularYouTube || regularYouTube) {
            scope.launch {
                val channel = try {
                    IosRegularYouTube.channelForArtist(track, known, name)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                if (fromPlayer && (!nowPlayingOpen || player.song?.videoId != track.videoId ||
                    player.song?.queueEntryId != track.queueEntryId)
                ) return@launch
                if (channel == null || !runCatching { uriHandler.openUri("https://www.youtube.com/channel/$channel") }.isSuccess) {
                    IosPlayerHost.showMessage(
                        if (IosCustomization.language.value == "ko") "$name YouTube 채널을 열 수 없어요."
                        else "Couldn't open the YouTube channel for $name.",
                    )
                }
            }
            return
        }
        sheetMotion.close()
        if (known != null) openDetail(known, name, "Artist", null, BrowseType.ARTIST)
        else scope.launch {
            YtMusicRepository.findArtistPageId(name).getOrNull()
                ?.let { openDetail(it, name, "Artist", null, BrowseType.ARTIST) }
                ?: IosPlayerHost.showMessage("Couldn't find $name")
        }
    }
    var lyrics by remember(song?.videoId) { mutableStateOf<List<LyricLine>?>(null) }
    var lyricsSource by remember(song?.videoId) { mutableStateOf<LyricsSource?>(null) }
    var lyricsChecked by remember(song?.videoId) { mutableStateOf(false) }
    val durationKnown = player.durationMs > 0
    // Per-provider picker state, mirroring MainViewModel: hits are kept so choosing one is instant.
    var providerStates by remember(song?.videoId) { mutableStateOf(LyricsSource.entries.associateWith { LyricsProviderState.NOT_FETCHED }) }
    val providerHits = remember(song?.videoId) { mutableMapOf<LyricsSource, LyricsRepository.Result>() }
    // A provider picked by hand for this track earlier, kept across leaving it and coming back.
    var selectedProvider by remember(song?.videoId) { mutableStateOf(song?.let { LyricsPicks[it.videoId] }) }
    fun showLyrics(r: LyricsRepository.Result) { lyrics = r.lines; lyricsSource = r.source; lyricsChecked = true }
    fun fetchProvider(s: LyricsSource?) { // null = the automatic lookup across all enabled providers
        val sg = song ?: return
        val all = s == null
        scope.launch {
            val sources = if (all) lyricsSourceSet.takeIf { syncedLyrics }.orEmpty() else setOf(s!!)
            val availableSources = if (sg.isRegularYouTube) sources - LyricsSource.YOUTUBE_MUSIC else sources
            // Switched off (or every source unticked): nothing to look up, as MainViewModel.loadLyrics.
            if (availableSources.isEmpty()) { lyrics = null; lyricsSource = null; lyricsChecked = true; return@launch }
            val found = LyricsRepository.lyrics(
                sg.videoId, sg.title, sg.artist, player.durationMs, sg.albumName, availableSources,
                if (all) AppSettings.lyricsSourceOrder.value else listOf(s!!), all && AppSettings.prioritizeSyllableSync.value,
                onSourceStarted = { providerStates = providerStates + (it to LyricsProviderState.FETCHING) },
                onSourceResult = { p, r ->
                    providerStates = providerStates + (p to if (r == null) LyricsProviderState.NOT_FOUND else LyricsProviderState.FOUND)
                    if (r != null) { providerHits[p] = r; if (selectedProvider == p) showLyrics(r) }
                },
                onSourceCancelled = { p ->
                    if (providerStates[p] == LyricsProviderState.FETCHING) providerStates = providerStates + (p to LyricsProviderState.NOT_FETCHED)
                    // A tap during the priority race: honour it with a dedicated request.
                    if (selectedProvider == p) fetchProvider(p)
                },
            )
            if (all) {
                val chosen = selectedProvider?.let(providerHits::get) ?: found
                lyrics = chosen?.lines
                lyricsSource = chosen?.source
                lyricsChecked = true
            }
        }
    }
    LaunchedEffect(song?.videoId, durationKnown, syncedLyrics, lyricsSourceSet) {
        if (song == null || !durationKnown) return@LaunchedEffect
        // The hand-picked provider alone, as MainViewModel.loadLyrics; the usual race only on a miss.
        val pick = selectedProvider?.takeIf { syncedLyrics && it in lyricsSourceSet }
        if (pick != null) {
            fetchProvider(pick)
            snapshotFlow { providerStates[pick] }.first { it == LyricsProviderState.FOUND || it == LyricsProviderState.NOT_FOUND }
            if (providerStates[pick] == LyricsProviderState.FOUND) return@LaunchedEffect
        }
        fetchProvider(null)
    }
    fun selectProvider(s: LyricsSource) {
        selectedProvider = s
        song?.let { LyricsPicks[it.videoId] = s }
        when (providerStates[s]) {
            LyricsProviderState.FOUND -> providerHits[s]?.let(::showLyrics)
            LyricsProviderState.NOT_FETCHED, null -> fetchProvider(s)
            else -> Unit // FETCHING applies on completion; NOT_FOUND is inert
        }
    }

    // Test hooks: SIMCTL_CHILD_LAYA_ADDON=<url> installs that addon; SIMCTL_CHILD_LAYA_ADDON_PLAY=<query> then
    // plays the first addon hit (what tapping a row in the Addons tab does).
    LaunchedEffect(Unit) {
        val env = NSProcessInfo.processInfo.environment
        if (env.keys.any { it.toString().startsWith("LAYA_") }) AppSettings.setOnboardingComplete() // hooks skip the intro
        if (env["LAYA_NERD"] != null) AppSettings.setShowNerdStats(true)
        (env["LAYA_CROSSFADE"] as? String)?.toIntOrNull()?.let(AppSettings::setCrossfadeSeconds)
        if (env["LAYA_AUTOMIX"] != null) AppSettings.setSmartFadeEnabled(env["LAYA_AUTOMIX"] == "1")
        // LAYA_REORDER=1 moves the first addon down one place; LAYA_UA=<agent> sets the first addon's custom User-Agent.
        SourceRegistry.configs.value.filter { it.kind == SourceKind.ADDON }.let { addons ->
            if (env["LAYA_REORDER"] != null && addons.size > 1) SourceRegistry.reorderAddons(addons.map { it.id }.let { it.drop(1) + it.take(1) })
            (env["LAYA_UA"] as? String)?.let { ua -> addons.firstOrNull()?.let { SourceRegistry.update(it.copy(userAgent = ua)) } }
        }
        // LAYA_ADDON=jiosaavn switches the built-in JioSaavn source on and plays from it.
        if (env["LAYA_ADDON"] == "jiosaavn") SourceRegistry.configs.value.firstOrNull { it.kind == SourceKind.JIOSAAVN }?.let { SourceRegistry.setEnabled(it.id, true) }
        (env["LAYA_ADDON"] as? String)?.takeIf { it != "jiosaavn" }?.let { url ->
            if (SourceRegistry.duplicateOf(url) == null) SourceRegistry.identify(url).getOrNull()?.let(SourceRegistry::add)
        }
        if (env["LAYA_ADDON"] == "jiosaavn") (env["LAYA_ADDON_PLAY"] as? String)?.let { q ->
            SourceRegistry.active().firstOrNull { it.kind == SourceKind.JIOSAAVN }?.search(q, limit = 5)?.let { if (it.isNotEmpty()) player.play(it, 0) }
            return@LaunchedEffect
        }
        (env["LAYA_ADDON_PLAY"] as? String)?.let { q ->
            val wanted = (env["LAYA_ADDON"] as? String)?.let { SourceRegistry.duplicateOf(it)?.id }
            SourceRegistry.active().filterIsInstance<AddonSource>().let { l -> l.firstOrNull { it.configId == wanted } ?: l.firstOrNull() }?.search(q, limit = 20)
                ?.let { if (it.isNotEmpty()) player.play(it, 0) }
        }
    }

    LaunchedEffect(Unit) {
        val env = NSProcessInfo.processInfo.environment
        // LAYA_SEEK_TEST=<seconds,seconds,...> seeks there in turn (12 s apart) once the track plays.
        (env["LAYA_SEEK_TEST"] as? String)?.let { list ->
            while (player.durationMs <= 0 || !player.isPlaying) kotlinx.coroutines.delay(500)
            kotlinx.coroutines.delay(8_000)
            list.split(',').mapNotNull { it.trim().toLongOrNull() }.forEach { s ->
                println("LAYA_SEEK_TEST: seek to ${s}s")
                player.seekTo(s * 1000)
                kotlinx.coroutines.delay(12_000)
            }
        }
        // LAYA_KARAOKE=1 turns neural karaoke on once the track plays (it goes off by itself at the next track).
        if (env["LAYA_KARAOKE"] == "1") {
            while (player.durationMs <= 0 || !player.isPlaying) kotlinx.coroutines.delay(500)
            com.music.laya.playback.Karaoke.setEnabled(true)
        }
    }

    // Test hook: `simctl launch` with SIMCTL_CHILD_LAYA_AUTOPLAY=<query> searches and plays the first hit.
    LaunchedEffect(Unit) {
        val q = NSProcessInfo.processInfo.environment["LAYA_AUTOPLAY"] as? String ?: return@LaunchedEffect
        YtMusicRepository.search(q, SearchFilter.SONGS).getOrNull()
            ?.mapNotNull { (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song }
            ?.let { if (it.isNotEmpty()) player.play(it, 0) }
        // LAYA_SEEK_END=<seconds> jumps that far from the end of the first track once it plays, to watch the transition.
        (NSProcessInfo.processInfo.environment["LAYA_SEEK_END"] as? String)?.toLongOrNull()?.let { s ->
            while (player.durationMs <= 0 || !player.isPlaying) kotlinx.coroutines.delay(500)
            // With Automix on, wait until both tracks of the pair are measured, so the jump lands on a planned blend.
            if (AppSettings.smartFadeEnabled.value) {
                val ready = setOf(com.music.laya.data.settings.TrackAnalysisState.ANALYSED, com.music.laya.data.settings.TrackAnalysisState.REFINING)
                while (AppSettings.smartAnalysis.value.let { it.current !in ready || it.next !in ready }) kotlinx.coroutines.delay(2000)
                println("LAYA_SEEK_END: both tracks analysed; jumping")
            }
            player.seekTo(player.durationMs - s * 1000)
        }
    }

    // A tapped invite link opens the Listen Together page, which asks before joining.
    LaunchedEffect(invite) {
        if (invite != null && stack.lastOrNull() !== IosPage.ListenTogether) stack = stack + IosPage.ListenTogether
    }

    // Test hooks: SIMCTL_CHILD_LAYA_DOWNLOAD=<search text> downloads its top song result; LAYA_PLAY_DOWNLOADS=1 plays the Downloads page's first song.
    LaunchedEffect(Unit) {
        val env = NSProcessInfo.processInfo.environment
        (env["LAYA_DOWNLOAD"] as? String)?.let { q ->
            YtMusicRepository.search(q, SearchFilter.SONGS).getOrNull()
                ?.firstNotNullOfOrNull { (it as? SearchResult.Track)?.song ?: (it as? SearchResult.TopTrack)?.song }
                ?.let { println("LAYA_DOWNLOAD ${it.videoId} ${it.title}"); IosDownloads.enqueue(it) }
        }
        if (env["LAYA_PLAY_DOWNLOADS"] != null) {
            kotlinx.coroutines.delay(2_000)
            (IosDownloads.page().songs as? UiState.Success)?.data?.let { if (it.isNotEmpty()) player.play(it, 0) }
        }
    }

    val replayOpen = stack.lastOrNull() === IosPage.Replay || replayStory != null || showReplayShare || (tab == IosTab.Library && stack.isEmpty())
    val (replay, setReplayPeriod) = rememberReplayState(replayOpen)
    val replayCards = remember(replay.summary) { replay.summary?.takeUnless { it.isEmpty }?.cards().orEmpty() }
    // Debug only: SIMCTL_CHILD_LAYA_SEED_PLAYS=1 fills the listening record with fake plays (never set in normal use).
    LaunchedEffect(Unit) {
        if (NSProcessInfo.processInfo.environment["LAYA_SEED_PLAYS"] != null) seedFakePlays()
    }

    // Test hook: SIMCTL_CHILD_LAYA_OPEN=player | settings | search | artist:<name> opens that screen.
    LaunchedEffect(Unit) {
        val what = NSProcessInfo.processInfo.environment["LAYA_OPEN"] as? String ?: return@LaunchedEffect
        when {
            what == "player" -> { kotlinx.coroutines.delay(12_000); nowPlayingOpen = true }
            // player-menu | player-sleep | player-info | player-output | player-pipeline: the player with that sheet raised.
            what.startsWith("player-") -> {
                kotlinx.coroutines.delay(12_000); if (!what.endsWith("output") && !what.endsWith("pipeline") && !what.endsWith("share")) nowPlayingOpen = true; kotlinx.coroutines.delay(2_000)
                when (what.removePrefix("player-")) {
                    "menu" -> menuSong = player.song
                    "sleep" -> sleepPicker = true
                    "info" -> infoTarget = player.song
                    "output" -> testSheet = "output"
                    "pipeline" -> testSheet = "pipeline"
                    "share" -> testSheet = "lyrics"
                }
            }
            what == "settings" -> stack = stack + IosPage.Settings
            // replay | replay:weekly|monthly|yearly|lifetime | replay-story:<PAGE> | replay-share[:<PAGE>]
            what.startsWith("replay") -> {
                val arg = what.substringAfter(':', "")
                if (what.startsWith("replay:")) {
                    kotlinx.coroutines.delay(1_000)
                    setReplayPeriod(when (arg) { "weekly" -> ReplayPeriod.THIS_WEEK; "monthly" -> ReplayPeriod.THIS_MONTH; "lifetime" -> ReplayPeriod.ALL_TIME; else -> ReplayPeriod.THIS_YEAR })
                }
                stack = stack + IosPage.Replay
                if (what.startsWith("replay-")) {
                    kotlinx.coroutines.delay(3_000)
                    val page = ReplayStoryPage.entries.firstOrNull { it.name.equals(arg, true) }
                    if (what.startsWith("replay-story")) replayStory = page ?: ReplayStoryPage.INTRO
                    else { replaySharePage = page; showReplayShare = true }
                }
            }
            what == "downloads" -> stack = stack + IosPage.Detail(IosDownloads.page())
            what == "search" -> selectedTab = IosTab.Search
            what == "library" -> selectedTab = IosTab.Library
            what == "sources" -> stack = stack + IosPage.Sources
            what == "party" -> stack = stack + IosPage.ListenTogether
            what.startsWith("artist:") -> YtMusicRepository.search(what.removePrefix("artist:"), SearchFilter.ARTISTS).getOrNull()
                ?.firstNotNullOfOrNull { (it as? SearchResult.Browse)?.item }
                ?.let { openDetail(it.browseId, it.title, it.subtitle, it.thumbnailUrl, it.type) }
        }
    }

    val homeList = rememberLazyListState()
    val settingsState = rememberSaveableStateHolder()
    val exploreList = rememberLazyListState()
    val libraryList = rememberLazyListState()
    val searchList = rememberLazyListState()
    val homePull = rememberPullToRefreshState()
    val explorePull = rememberPullToRefreshState()
    val libraryPull = rememberPullToRefreshState()
    val mixesList = rememberLazyListState()
    /** A new playback route; search's answers came from the old one, so they are dropped when the source changes. */
    fun changePlaybackMode(mode: IosPlaybackMode) {
        if (mode.usesRegularYouTube != regularYouTube) {
            regularJob?.cancel()
            regularResults = null
            suggestions = emptyList()
            typeahead = emptyList()
            searchSubmitted = false
        }
        player.setPlaybackMode(mode)
    }
    // The search box's focus, asked for when the Search tab is opened (keyboard up at once, as YouTube Music's) or
    // tapped again while showing (as Apple Music's).
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var focusSearch by remember { mutableStateOf(false) }
    LaunchedEffect(focusSearch, tab) {
        if (!focusSearch || tab != IosTab.Search) return@LaunchedEffect
        // Not until the tab switch has finished: Search rises in a transition layer and is composed again in place
        // once it lands, which drops a focus taken earlier (the keyboard came up and went straight back down).
        kotlinx.coroutines.delay(SEARCH_FOCUS_AFTER_MS)
        runCatching { searchFocus.requestFocus() }
        focusSearch = false
    }
    fun selectTab(index: Int) {
        val next = visibleTabs.getOrNull(index) ?: return
        val again = next == tab && stack.isEmpty()
        focusManager.clearFocus()
        selectedTab = next
        stack = emptyList()
        focusSearch = next == IosTab.Search && (again || query.isBlank())
    }
    // A tap on the status bar, as any iOS scroll view answers: the open tab's list back to its top.
    androidx.compose.runtime.DisposableEffect(tab) {
        val observer = platform.Foundation.NSNotificationCenter.defaultCenter.addObserverForName(
            "LayaScrollToTop", null, platform.Foundation.NSOperationQueue.mainQueue,
        ) { _ ->
            if (stack.isEmpty()) {
                val list = when (tab) {
                    IosTab.Home -> homeList
                    IosTab.Explore -> exploreList
                    IosTab.Radio -> mixesList
                    IosTab.Library -> libraryList
                    IosTab.Search -> searchList
                }
                scope.launch { list.animateScrollToItem(0) }
            }
        }
        onDispose { platform.Foundation.NSNotificationCenter.defaultCenter.removeObserver(observer) }
    }
    val mixesPull = rememberPullToRefreshState()
    val tabs = remember(visibleTabs) { visibleTabs.map { it.item } }
    val selectedTabIndex = visibleTabs.indexOf(tab)
    val navBarScroll = rememberFloatingTabBarScrollConnection()
    var barHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val duo by IosExpandedPhone.insets

    LayaTheme(darkTheme = darkTheme, systemFont = systemFont) {
        // The glass samples this layer; opaque like Android's, so it has something to blur.
        val windowBackground = MaterialTheme.colorScheme.background
        // Melo's colour background behind every page (drawn in its own layer below), inside the layer
        // the glass samples. iOS's icons all draw the gradient logo.
        val ambient = com.music.laya.ui.theme.rememberAmbientBackground(com.music.laya.ui.theme.ambientIdleColors(clearIcon = false))
        val appBackdrop = rememberLayerBackdrop(onDraw = remember(windowBackground) { { drawRect(windowBackground); drawContent() } })
        CompositionLocalProvider(LocalLiquidGlassEnabled provides true, LocalAppBackdrop provides appBackdrop, LocalImageSharer provides IosImageSharer, com.music.laya.ui.share.LocalVideoSharer provides IosVideoSharer) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                // In landscape the notch and Dynamic Island sit on a side edge; keep pages, tab bar and mini player clear of it.
                // An unfolded Duo's safe rectangle, which StatusBarHost used to clip the whole view to (IosExpandedPhone).
                BoxWithConstraints(Modifier.fillMaxSize().consumeWindowInsets(duo.consumed)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                    val noPadding = PaddingValues(bottom = barHeight)
                    Box(Modifier.fillMaxSize().layerBackdrop(appBackdrop).nestedScroll(navBarScroll)) {
                        // In a layer of its own, so its drift redraws only itself, not the pages over it.
                        com.music.laya.ui.theme.AmbientBackgroundLayer(ambient, Modifier.matchParentSize())
                        // One page of the stack (null: the tab's own page). A function of the page so the page under the
                        // top one can be drawn too, behind a back swipe or a push, as UINavigationController shows it.
                        val pageStates = rememberSaveableStateHolder()
                        val renderPage: @Composable (IosPage?, IosTab) -> Unit = { top, pageTab ->
                        // A detail page draws its own header up under the status bar (as Android's edge to edge does), so only the other pages are inset here.
                        // Pages that draw behind the status bar themselves (Android's edge-to-edge detail and Replay).
                        val onDetail = top is IosPage.Detail || top === IosPage.Replay
                        Box(Modifier.fillMaxSize().then(if (onDetail) Modifier else Modifier.windowInsetsPadding(WindowInsets.statusBars))) {
                            when (pageTab.takeIf { top == null }) {
                            null -> {
                                when (top) {
                                    is IosPage.Detail -> key(top) {
                                        var activeShelf by remember { mutableStateOf<HomeShelf?>(null) }
                                        // The Downloads page is rebuilt as songs are saved or deleted.
                                        val downloaded by IosDownloads.savedIds.collectAsState()
                                        val loaded = if (top.page.browseId == DOWNLOADS_BROWSE_ID) remember(downloaded) { IosDownloads.page() } else top.page
                                        // The release's save and the artist's subscribe star, as Android's toggleLibrary /
                                        // toggleSubscription: flipped at once, put back if YouTube refuses, and the Library
                                        // reloaded once it takes, since its Albums / Subscriptions shelves are now out of date.
                                        var saved by remember { mutableStateOf(loaded.library?.saved) }
                                        var subscribed by remember { mutableStateOf(loaded.subscription?.subscribed) }
                                        val page = loaded.copy(
                                            library = loaded.library?.let { it.copy(saved = saved ?: it.saved) },
                                            subscription = loaded.subscription?.let { it.copy(subscribed = subscribed ?: it.subscribed) },
                                        )
                                        val mixContinuation = page.continuation.takeIf { YtMusicRepository.isRadioMix(page.browseId) }
                                        fun toggle(target: Boolean, show: (Boolean) -> Unit, write: suspend () -> Result<Unit>) {
                                            show(target)
                                            scope.launch { if (write().isSuccess) loadLibrary() else show(!target) }
                                        }
                                        DetailScreen(
                                            page = page,
                                            // Both are the account's, so a guest isn't shown the buttons.
                                            onToggleLibrary = page.library?.takeIf { signedIn }?.let { lib ->
                                                { toggle(!lib.saved, { saved = it }) { YtMusicRepository.setSaved(lib.playlistId, !lib.saved) } }
                                            },
                                            onToggleSubscription = page.subscription?.takeIf { signedIn }?.let { sub ->
                                                { toggle(!sub.subscribed, { subscribed = it }) { YtMusicRepository.setSubscribed(sub.channelId, !sub.subscribed) } }
                                            },
                                            currentSong = song,
                                            isPlaying = player.isPlaying,
                                            onSongClick = { songs, i ->
                                                // A Spotify page lists songs not (or never) found on YouTube Music; play the rest in order.
                                                val picked = songs.getOrNull(i)
                                                if (picked?.isUnresolvedSpotify != true) {
                                                    val playable = songs.filterNot { it.isUnresolvedSpotify }
                                                    playSelection(playable, playable.indexOf(picked).coerceAtLeast(0), mixContinuation)
                                                }
                                            },
                                            // A row held on one of the account's playlists carries that playlist, so its menu can offer
                                            // "Remove from playlist" for this exact entry without waiting for a lookup.
                                            onSongLongPress = { track ->
                                                menuSong = if (page.type == BrowseType.PLAYLIST && track.setVideoId != null) {
                                                    track.copy(
                                                        playbackSource = page.title,
                                                        playbackSourceId = page.browseId,
                                                        playbackSourceType = com.music.laya.data.model.PlaybackSourceType.BROWSE,
                                                    )
                                                } else track
                                            },
                                            onSongSwipe = ::swipe,
                                            onShuffle = { songs ->
                                                if (songs.isNotEmpty()) {
                                                    AppSettings.setShuffleEnabled(true)
                                                    playSelection(songs, songs.indices.random(), mixContinuation)
                                                }
                                            },
                                            onSectionItemClick = { item ->
                                                item.browseId?.let { openDetail(it, item.title, item.subtitle, item.thumbnailUrl, BrowseType.ALBUM) }
                                            },
                                            onArtistClick = { id, name -> openDetail(id, name, artistLabel, null, BrowseType.ARTIST) },
                                            onAddSuggested = {}, // needs sign-in
                                            onDownloadSongs = { songs -> IosDownloads.enqueueAll(songs.filterNot { it.isUnresolvedSpotify }) },
                                            contentPadding = noPadding,
                                            activeShelf = activeShelf,
                                            onActiveShelfChange = { activeShelf = it },
                                        )
                                    }
                                    is IosPage.Mood -> MoodGenrePlaylistsScreen(
                                        title = top.item.title,
                                        state = top.shelves,
                                        listState = rememberLazyListState(),
                                        onItemClick = { item ->
                                            item.toSong()?.let { playSelection(listOf(it), 0) } // AutoPlay carries on as the radio
                                                ?: openShelfItem(item)
                                        },
                                        onRetry = { stack = stack.dropLast(1); openMood(top.item) },
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                    )
                                    IosPage.Replay -> ReplayScreen(
                                        state = replay,
                                        holder = account?.name.orEmpty(),
                                        onPeriodChange = setReplayPeriod,
                                        onOpenStory = { replayStory = it },
                                        // Android starts a station off the tapped track; AutoPlay carries on as the radio here.
                                        onPlaySong = { playSelection(listOf(it), 0) },
                                        onOpenArtist = { id, name ->
                                            if (id != null) openDetail(id, name, artistLabel, null, BrowseType.ARTIST)
                                            else scope.launch {
                                                YtMusicRepository.search(name, SearchFilter.ARTISTS).getOrNull()
                                                    ?.firstNotNullOfOrNull { (it as? SearchResult.Browse)?.item }
                                                    ?.let { openDetail(it.browseId, it.title, it.subtitle, it.thumbnailUrl, it.type) }
                                            }
                                        },
                                        onOpenAlbum = { id, title, artist, art ->
                                            if (id != null) openDetail(id, title, artist.orEmpty(), art, BrowseType.ALBUM)
                                        },
                                        onShare = { replaySharePage = null; showReplayShare = true },
                                        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp, bottom = barHeight),
                                        landingPage = replayLandingPage,
                                    )
                                    IosPage.Customization -> IosCustomizationScreen(barHeight)
                                    IosPage.HomeLayout -> com.music.laya.ui.screens.HomeLayoutScreen(
                                        feed = (home as? UiState.Success)?.data.orEmpty(),
                                        profile = homePlaylistProfile,
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                    )
                                    IosPage.Settings, is IosPage.SettingsSection -> {
                                        val category = (top as? IosPage.SettingsSection)?.category
                                        settingsState.SaveableStateProvider(category?.name ?: "settings") {
                                            SettingsScreen(
                                                windowWidth = this@BoxWithConstraints.maxWidth,
                                                signedIn = signedIn,
                                                account = account,
                                                onSignIn = { loginGate = true },
                                                onSignOut = { scope.launch { IosAuth.signOut() } },
                                                contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                                // Opens the account page; Last.fm / Spotify / Discord live behind it on Android (5e).
                                                onEqualizer = { stack = stack + IosPage.Equalizer },
                                                onOpenReplay = { replayLandingPage = ReplayStoryPage.INTRO; stack = stack + IosPage.Replay },
                                                onSources = { stack = stack + IosPage.Sources },
                                                onListenTogether = { stack = stack + IosPage.ListenTogether },
                                                onAccountScrobbling = { stack = stack + IosPage.Account },
                                                onSpotifyCanvasAuth = { stack = stack + IosPage.Account },
                                                onEditSignatureApi = { editingSignatureApi = true },
                                                onAppLanguage = { showLanguage = true },
                                                onPlayerPreferences = { stack = stack + IosPage.Customization },
                                                playerPreferencesSubtitle = iosText(
                                                    "가사, 하단 버튼, 다운로드 및 CarPlay",
                                                    "Lyrics, buttons, downloads and CarPlay",
                                                ),
                                                onHomeLayout = { stack = stack + IosPage.HomeLayout },
                                                onProxySettings = { showConnectionSetup = true },
                                                category = category,
                                                iosPlaybackMode = playbackMode,
                                                onIosPlaybackModeChange = { mode -> changePlaybackMode(mode) },
                                                iosProxyScope = proxyMode.ordinal,
                                                // Read with proxyMode so a change of scope re-asks the native side.
                                                restartPending = proxyMode.let { native?.proxyRestartPending() == true },
                                                onQuitApp = native?.let { host -> { host.quitApp() } },
                                                onIosProxyScopeChange = native?.let { host ->
                                                    { scope ->
                                                        val wanted = IosAppProxyMode.entries[scope.coerceIn(0, 2)]
                                                        catalogProxyNotice = host.setYouTubeProxyMode(wanted)
                                                            .takeUnless { it == IosCatalogProxyChange.Unchanged }
                                                        proxyMode = host.savedProxyMode()
                                                        // Lists only sends the music direct, where YouTube Music blocks
                                                        // songs in some regions: regular YouTube and lossless play it.
                                                        if (proxyMode == IosAppProxyMode.ListsOnly) {
                                                            changePlaybackMode(IosPlaybackMode.REGULAR_YOUTUBE_WITH_ADDONS)
                                                        }
                                                    }
                                                },
                                                onOpenCategory = { stack = stack + IosPage.SettingsSection(it) },
                                            )
                                        }
                                    }
                                    IosPage.Spotify -> SpotifyLibraryScreen(
                                        onOpenPlaylist = { openDetail(SPOTIFY_PAGE_PREFIX + it.id, it.name, it.owner ?: "Spotify", it.imageUrl, BrowseType.PLAYLIST) },
                                        onOpenLogin = { showSpotifyLogin = true },
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                    )
                                    IosPage.ListenTogether -> ListenTogetherScreen(
                                        signedIn = signedIn,
                                        inviteCode = invite?.code,
                                        inviteServer = invite?.serverUrl,
                                        onInviteHandled = JamInviteLink::handled,
                                        onSignIn = { loginGate = true },
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                        onEditServer = { editingPartyServer = true },
                                    )
                                    IosPage.Sources -> SourcesPage(
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                        onVerify = { provider, configId -> verifying = provider to configId },
                                    )
                                    IosPage.Equalizer -> EqualizerScreen(
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                    )
                                    IosPage.Account -> IosAccountPage(
                                        signedIn = signedIn,
                                        account = account,
                                        onSignIn = { loginGate = true },
                                        // Removes the login in use; the next one takes over.
                                        onSignOut = { scope.launch { IosAuth.activeAccountId.value?.let { IosAuth.remove(it) } } },
                                        onSpotify = { if (spotifyConnected) stack = stack + IosPage.Spotify else showSpotifyLogin = true },
                                        onSpotifyDisconnect = { scope.launch { IosSpotify.signOut() } },
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                    )
                                    is IosPage.History -> HistoryScreen(
                                        state = top.songs,
                                        listState = rememberLazyListState(),
                                        currentSong = song,
                                        isPlaying = player.isPlaying,
                                        onSongClick = { songs, i -> playSelection(songs, i) },
                                        onSongLongPress = { menuSong = it; menuFromHistory = true },
                                        onSongSwipe = ::swipe,
                                        onRetry = { stack = stack.dropLast(1); openHistory() },
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                    )
                                    IosPage.Recognize -> com.music.laya.ui.screens.RecognitionScreen(
                                        // The microphone prompt, if one is needed, is asked by the recorder itself.
                                        onListen = { com.music.laya.data.recognition.MusicRecognizer.start() },
                                        onPlay = { s -> playSelection(listOf(s), 0) },
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                        // Control Center controls arrived in iOS 18 (LayaWidgets' RecognizeControl).
                                        shortcut = com.music.laya.ui.screens.RecognitionShortcut.CONTROL_CENTER.takeIf {
                                            (platform.UIKit.UIDevice.currentDevice.systemVersion.substringBefore('.').toIntOrNull() ?: 0) >= 18
                                        },
                                    )
                                    IosPage.YouTubePlaylists -> {
                                        val title = iosText("YouTube 재생목록", "YouTube playlists")
                                        var playlists by remember(sessionVersion) { mutableStateOf<UiState<List<ShelfItem>>>(UiState.Loading) }
                                        var retry by remember { mutableIntStateOf(0) }
                                        LaunchedEffect(sessionVersion, retry) {
                                            playlists = UiState.Loading
                                            try {
                                                playlists = UiState.Success(IosRegularYouTube.accountPlaylists())
                                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                                throw cancelled
                                            } catch (failure: Exception) {
                                                playlists = UiState.Error(friendly(failure))
                                            }
                                        }
                                        // Keep the exact saved playlist IDs already present in the account's Music
                                        // library too. Opening those cards still uses the direct YouTube playlist reader.
                                        val savedCards = if (IosNative.host?.regularYouTubeLibraryDirect() == true) {
                                            (library as? UiState.Success)?.data?.shelves
                                                ?.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
                                                ?.items.orEmpty().mapNotNull { item ->
                                                    val id = item.browseId?.let(IosRegularYouTube::directPlaylistId)
                                                        ?.takeUnless { it == IosRegularYouTube.LIKED_MUSIC }
                                                    id?.let { item.copy(browseId = it) }
                                                }
                                        } else emptyList()
                                        val cards = ((playlists as? UiState.Success)?.data.orEmpty() + savedCards).distinctBy { it.browseId }
                                        val state = if (cards.isNotEmpty()) UiState.Success(cards) else playlists
                                        when (state) {
                                            is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator()
                                            }
                                            is UiState.Error -> Box(Modifier.fillMaxSize().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) {
                                                MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = { retry++ })
                                            }
                                            is UiState.Success -> if (state.data.isEmpty()) {
                                                Box(Modifier.fillMaxSize().padding(top = 64.dp), contentAlignment = Alignment.TopCenter) {
                                                    MessageState(stringResource(Res.string.library_empty))
                                                }
                                            } else LibraryGridPage(
                                                shelf = HomeShelf(title, state.data),
                                                gridState = rememberLazyGridState(),
                                                onItemClick = ::openShelfItem,
                                                onItemLongPress = {},
                                                contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                            )
                                        }
                                    }
                                    is IosPage.ShowAll -> LibraryGridPage(
                                        shelf = top.shelf,
                                        gridState = rememberLazyGridState(),
                                        onItemClick = {
                                            it.toSong()?.let { s -> playSelection(listOf(s), 0) }
                                                ?: if (top.shelf.title == YtMusicRepository.PLAYLISTS_SHELF) openLibraryPlaylist(it) else openShelfItem(it)
                                        },
                                        onItemLongPress = { it.toSong()?.let { s -> menuSong = s } },
                                        contentPadding = PaddingValues(top = 56.dp, bottom = barHeight),
                                    )
                                    null -> Unit
                                }
                            }
                            IosTab.Home -> HomeScreen(
                                state = home,
                                customizeSections = true,
                                playlistProfile = homePlaylistProfile,
                                listState = homeList,
                                onItemClick = { item, shelfTitle ->
                                    // The tapped card plus the rest of its shelf's tracks as the queue.
                                    val direct = IosNative.host?.regularYouTubeLibraryDirect() == true &&
                                        (regularYouTube || homeMusicUnavailable)
                                    val shelf = (home as? UiState.Success)?.data?.firstOrNull { it.title == shelfTitle }
                                    val fromDirectRecents = direct && homeMusicUnavailable && shelfTitle == "Recents"
                                    val shelfTracks = shelf?.items?.songs().orEmpty()
                                    val tracks = if (fromDirectRecents) shelfTracks.map { it.copy(isRegularYouTube = true) } else shelfTracks
                                    val tapped = item.toSong()?.let { if (fromDirectRecents) it.copy(isRegularYouTube = true) else it }
                                    val directPlaylist = item.browseId?.takeIf {
                                        it == YtMusicRepository.LIKED_MUSIC ||
                                            shelfTitle == HomeSection.MY_PLAYLIST.english
                                    }?.takeIf { direct && signedIn }?.let(IosRegularYouTube::directPlaylistId)
                                    when {
                                        tapped == null -> openShelfItem(if (directPlaylist == null) item else item.copy(browseId = directPlaylist))
                                        else -> playSelection(tracks.ifEmpty { listOf(tapped) },
                                            tracks.indexOfFirst { it.videoId == tapped.videoId }.coerceAtLeast(0))
                                    }
                                },
                                onItemLongPress = { it.toSong()?.let { s -> menuSong = s } },
                                onRetry = { scope.launch { home = UiState.Loading; loadHome() } },
                                refreshing = homeRefreshing,
                                onRefresh = { scope.launch { homeRefreshing = true; loadHome(); homeRefreshing = false } },
                                pullState = homePull,
                                contentPadding = noPadding,
                                title = iosText("지금 듣기", "Listen now"),
                                signedIn = signedIn,
                                onSignIn = { loginGate = true },
                                currentSong = song,
                                isPlaying = player.isPlaying,
                                onLoadMore = ::loadMoreHome,
                                loadingMore = homePaging || homePending > 0,
                                recentlyPlayedLoading = recentsLoading,
                                dials = com.music.laya.ui.home.HomeDialInputs(
                                    chips = homeChips,
                                    selectedChip = homeChip,
                                    onSelectChip = { picked ->
                                        homeChip = picked
                                        homeChipJob?.cancel()
                                        if (picked != null) {
                                            homeChipShelves = UiState.Loading
                                            homeChipJob = scope.launch {
                                                YtMusicRepository.home(picked.params)
                                                    .onSuccess { homeChipShelves = UiState.Success(it.shelves) }
                                                    .onFailure { homeChipShelves = UiState.Error(friendly(it)) }
                                            }
                                        }
                                    },
                                    chipShelves = homeChipShelves,
                                    library = (library as? UiState.Success)?.data,
                                    onHistory = if (signedIn) ({ openHistory() }) else null,
                                ),
                            )
                            IosTab.Explore -> ExploreScreen(
                                state = explore,
                                listState = exploreList,
                                onCategoryClick = ::openMood,
                                onRetry = { scope.launch { explore = UiState.Loading; loadExplore() } },
                                refreshing = false,
                                onRefresh = { scope.launch { loadExplore() } },
                                pullState = explorePull,
                                contentPadding = noPadding,
                            )
                            IosTab.Radio -> MixesScreen(
                                title = stringResource(Res.string.radio),
                                state = mixes,
                                signedIn = signedIn,
                                listState = mixesList,
                                // A mix opens as the playlist it is, as its card does on Home.
                                onItemClick = ::openShelfItem,
                                onRetry = { scope.launch { mixes = UiState.Loading; loadMixes() } },
                                onSignIn = { showLogin = true },
                                moodStations = moodStations,
                                refreshing = mixesRefreshing,
                                onRefresh = { scope.launch { mixesRefreshing = true; loadMixes(); mixesRefreshing = false } },
                                pullState = mixesPull,
                                contentPadding = noPadding,
                            )
                            IosTab.Library -> LibraryScreen(
                                signedIn = signedIn,
                                state = library,
                                listState = libraryList,
                                onShelfItemClick = {
                                    if (it.browseId == SPOTIFY_BROWSE_ID) stack = stack + IosPage.Spotify
                                    else if (it.browseId == DOWNLOADS_BROWSE_ID) stack = stack + IosPage.Detail(IosDownloads.page())
                                    else if (it.browseId == IosRegularYouTube.LIBRARY_PLAYLISTS) stack = stack + IosPage.YouTubePlaylists
                                    else it.toSong()?.let { s -> playSelection(listOf(s), 0) } ?: openLibraryPlaylist(it)
                                },
                                onShelfItemLongPress = { it.toSong()?.let { s -> menuSong = s } },
                                onNewPlaylist = {},
                                onShowAll = { stack = stack + IosPage.ShowAll(it) },
                                replay = {
                                    LibraryReplayEntry(
                                        cards = replayCards,
                                        loading = replay.loading,
                                        holder = account?.name.orEmpty(),
                                        memberSince = replay.memberSince,
                                        onOpenReplay = { page -> replayLandingPage = page; stack = stack + IosPage.Replay },
                                    )
                                },
                                onSignIn = { loginGate = true },
                                onRetry = { scope.launch { library = UiState.Loading; loadLibrary() } },
                                refreshing = libraryRefreshing,
                                onRefresh = { scope.launch { libraryRefreshing = true; loadLibrary(); libraryRefreshing = false } },
                                pullState = libraryPull,
                                contentPadding = noPadding,
                                onImportSpotifyPlaylist = { if (signedIn) showSpotifyImport = true else loginGate = true },
                                links = listOfNotNull(
                                    if (signedIn) LibraryLink(
                                        item = ShelfItem(
                                            title = iosText("YouTube 재생목록", "YouTube playlists"),
                                            subtitle = iosText("일반 YouTube에서 직접 불러오기", "Load directly from YouTube"),
                                            thumbnailUrl = null,
                                            videoId = null,
                                            browseId = IosRegularYouTube.LIBRARY_PLAYLISTS,
                                        ),
                                        icon = Icons.Rounded.SmartDisplay,
                                    ) else null,
                                    if (signedIn) LibraryLink(
                                        item = ShelfItem(
                                            title = iosText("YouTube에서 좋아요 표시한 음악", "Music liked on YouTube"),
                                            subtitle = iosText("일반 YouTube에서 직접 불러오기", "Load directly from YouTube"),
                                            thumbnailUrl = null,
                                            videoId = null,
                                            browseId = IosRegularYouTube.LIKED_MUSIC,
                                        ),
                                        icon = Icons.Rounded.Favorite,
                                    ) else null,
                                    LibraryLink(
                                        item = ShelfItem(
                                            title = stringResource(Res.string.downloads),
                                            subtitle = iosText("다운로드한 곡", "Downloaded songs"),
                                            thumbnailUrl = null,
                                            videoId = null,
                                            browseId = DOWNLOADS_BROWSE_ID,
                                        ),
                                        icon = Icons.Rounded.Download,
                                    ),
                                    // Only while signed in to Spotify; it opens that account's playlists rather than a browse page.
                                    LibraryLink(
                                        item = ShelfItem(
                                            title = stringResource(Res.string.spotify),
                                            subtitle = stringResource(Res.string.spotify_library_subtitle),
                                            thumbnailUrl = null,
                                            videoId = null,
                                            browseId = SPOTIFY_BROWSE_ID,
                                        ),
                                        icon = Icons.Rounded.Cloud,
                                        logo = Res.drawable.spotify_logo,
                                    ).takeIf { spotifyConnected },
                                ),
                                deviceItems = emptyList(),
                            )
                            IosTab.Search -> SearchScreen(
                                query = query,
                                onQueryChange = ::onQueryChange,
                                filter = if (searchSource == 3) SearchFilter.ALL else filter,
                                currentSong = song,
                                isPlaying = player.isPlaying,
                                onFilterChange = { filter = it; scope.launch { search() } },
                                results = if (searchSource == 3) regularResults else results,
                                loadingMore = searchSource == 0 && searchLoadingMore,
                                onLoadMore = { if (searchSource == 0) loadMoreSearch() },
                                listState = searchList,
                                scrollResetTrigger = if (searchSource == 3) regularSearchCount else 0,
                                focusRequested = false,
                                onFocusHandled = {},
                                onSongClick = { songs, i ->
                                    focusManager.clearFocus()
                                    songs.getOrNull(i)?.takeUnless { it.isRegularYouTube }?.let(::recordSong)
                                    playSelection(songs, i)
                                },
                                onSongLongPress = { menuSong = it },
                                onSongSwipe = ::swipe,
                                onTopResultPlay = { focusManager.clearFocus(); recordSong(it); playSelection(listOf(it), 0) },
                                onTopResultPlaylist = { recordSong(it); menuSong = it },
                                onBrowseClick = {
                                    focusManager.clearFocus()
                                    IosSearchHistory.record(SearchHistoryEntity(
                                        it.browseId, it.title, it.subtitle, it.thumbnailUrl,
                                        when (it.type) {
                                            BrowseType.ALBUM -> EntityType.ALBUM
                                            BrowseType.ARTIST -> EntityType.ARTIST
                                            BrowseType.PLAYLIST -> EntityType.PLAYLIST
                                            else -> EntityType.TRACK
                                        },
                                    ))
                                    openDetail(it.browseId, it.title, it.subtitle, it.thumbnailUrl, it.type)
                                },
                                history = if (searchSource == 3) emptyList() else searchHistory,
                                suggestions = if (searchSource == 0) suggestions else emptyList(),
                                typeaheadResults = if (searchSource == 0) typeahead else emptyList(),
                                onSubmit = ::submitSearch,
                                onSuggestionClick = ::searchFor,
                                onHistoryClick = { e ->
                                    focusManager.clearFocus()
                                    val s = e.toSong()
                                    when {
                                        s != null -> playSelection(listOf(s), 0)
                                        e.id.startsWith("q:") -> searchFor(e.title)
                                        else -> openDetail(e.id, e.title, e.subtitle, e.artworkUrl)
                                    }
                                },
                                onHistoryRemove = IosSearchHistory::remove,
                                onHistoryClear = IosSearchHistory::clear,
                                onTypeaheadLongPress = { menuSong = it },
                                sourceSwitcher = {
                                    SegmentedControl(
                                        options = listOf(
                                            stringResource(Res.string.search_source_yt_music),
                                            stringResource(Res.string.library),
                                            stringResource(Res.string.search_source_addons),
                                            stringResource(Res.string.search_source_youtube),
                                        ),
                                        selectedIndex = searchSource,
                                        onSelect = {
                                            if (it != searchSource) {
                                                regularJob?.cancel()
                                                searchSourceOverride = it
                                                suggestions = emptyList()
                                                typeahead = emptyList()
                                                if (query.isNotBlank()) {
                                                    when (it) {
                                                        0 -> scope.launch { search() }
                                                        2 -> searchAddons()
                                                        3 -> searchRegularYouTube()
                                                    }
                                                }
                                            }
                                        },
                                    )
                                },
                                // No Local Music folder on iOS yet: it answers "nothing", as Android does with none.
                                searchingLibrary = searchSource == 1,
                                libraryResults = if (query.isBlank()) null else UiState.Success(emptyList()),
                                searchingAddons = searchSource == 2,
                                addonResults = addonResults,
                                addonHistory = addonHistory,
                                onAddonHistoryClick = { query = it; searchAddons() },
                                onAddonHistoryRemove = IosSearchHistory::removeAddon,
                                onAddonHistoryClear = IosSearchHistory::clearAddons,
                                contentPadding = noPadding,
                                // The field lives in the top row beside the avatar (below), as in Android's top bar.
                                showField = false,
                                topPadding = 60.dp,
                                showSourceSwitcherWhileSearching = true,
                                showFilters = searchSource != 3,
                            )
                        }
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = barHeight))
                            if (top == null) {
                                // On a Duo the pages run under the status column, and its clock sat over the account
                                // button: the top row stops short of the strip.
                                Row(
                                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(
                                        start = 16.dp + (if (duo.railOnRight) 0.0 else duo.strip).dp,
                                        end = 8.dp + (if (duo.railOnRight) duo.strip else 0.0).dp,
                                        top = 8.dp,
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (pageTab == IosTab.Search) {
                                        SearchField(
                                            query = query,
                                            onQueryChange = ::onQueryChange,
                                            onSubmit = ::submitSearch,
                                            placeholder = stringResource(
                                                when (searchSource) {
                                                    1 -> Res.string.search_library_hint
                                                    2 -> Res.string.search_addons_hint
                                                    3 -> Res.string.search_regular_youtube_hint
                                                    else -> Res.string.search_hint
                                                },
                                            ),
                                            modifier = Modifier.weight(1f),
                                            focusRequester = searchFocus,
                                            trailing = {
                                                VoiceSearchButton(
                                                    onPartial = ::onQueryChange,
                                                    onResult = { spoken ->
                                                        onQueryChange(spoken)
                                                        submitSearch()
                                                    },
                                                )
                                                IconButton(onClick = { stack = stack + IosPage.Recognize }) {
                                                    Icon(
                                                        com.music.laya.ui.screens.RecognitionIcon,
                                                        contentDescription = stringResource(Res.string.recognize_title),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            },
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    } else Spacer(Modifier.weight(1f))
                                    IosTopPill(
                                        account = account,
                                        onHistory = if (pageTab == IosTab.Library && signedIn) ({ openHistory() }) else null,
                                        onAccount = { stack = stack + IosPage.Settings },
                                    )
                                }
                            } else {
                                IconButton(
                                    // A settings category closes before Settings itself does.
                                    onClick = {
                                        val onSettings = stack.lastOrNull() === IosPage.Settings
                                        if (!(onSettings && com.music.laya.ui.screens.SettingsPages.closePage())) stack = stack.dropLast(1)
                                    },
                                    modifier = Modifier.align(Alignment.TopStart).then(if (onDetail) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier).padding(8.dp)
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), CircleShape),
                                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                                if (top === IosPage.ListenTogether) {
                                    PartyPing(Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 20.dp))
                                }
                                if (top === IosPage.Replay) { // Android's Replay keeps the account in its top bar
                                    Box(Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars)
                                        .padding(top = 8.dp, end = 8.dp + (if (duo.railOnRight) duo.strip else 0.0).dp)) {
                                        IosTopPill(account = account, onHistory = null, onAccount = { stack = stack + IosPage.Settings })
                                    }
                                }
                            }
                        }
                        }
                        // Page motion, as UINavigationController's. A pushed page slides in from the right over the page
                        // it came from, which drifts a little left and dims; Back slides the page off to the right over
                        // the one under it; the back swipe drags the page with the finger, the page under it in view;
                        // a tab switch slides the tabs past each other, in the order of the tab bar.
                        //
                        // The first frame of a change is worked out here, in composition, from what was shown before:
                        // the effect below only starts on the frame after, and a new page drawn at rest on that first
                        // frame flashed fully into view for one frame (33 ms) before sliding in.
                        val pageWidth = this@BoxWithConstraints.constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val pageShift = remember { Animatable(0f) }
                        var shownDepth by remember { mutableStateOf(stack.size) }
                        var shownTab by remember { mutableStateOf(tab) }
                        var shownTop by remember { mutableStateOf(stack.lastOrNull()) }
                        // What is sliding away: the page Back takes off, or the tab being left (page and tab).
                        // (page, tab, index in its stack), the index keeping its saved state's key.
                        var outgoing by remember { mutableStateOf<Triple<IosPage?, IosTab, Int>?>(null) }
                        var outgoingIsTab by remember { mutableStateOf(false) }
                        var slideDir by remember { mutableStateOf(1f) }
                        // Search (the last tab, a circle of its own beside the bar) rises over the screen it was opened
                        // from, as a sheet does, and drops away again; the other tabs slide past each other.
                        val pageHeight = this@BoxWithConstraints.constraints.maxHeight.toFloat().coerceAtLeast(1f)
                        var runningTabMotion by remember { mutableStateOf(TabMotion.Slide) }
                        // Set by the back swipe, which has already slid the page off by the time the stack pops.
                        var swipedOff by remember { mutableStateOf(false) }
                        val tabChange = tab != shownTab
                        val pendingPush = !tabChange && stack.size > shownDepth
                        val pendingPop = !tabChange && stack.size < shownDepth && !swipedOff && shownTop != null
                        val tabDirection = if (tab > shownTab) 1f else -1f
                        LaunchedEffect(stack.size, tab) {
                            val depth = stack.size
                            val before = shownTop
                            val beforeTab = shownTab
                            val spring = spring<Float>(dampingRatio = 1f, stiffness = 500f)
                            when {
                                tab != beforeTab -> {
                                    val motion = tabMotion(from = beforeTab, to = tab)
                                    runningTabMotion = motion
                                    val direction = if (tab > beforeTab) 1f else -1f
                                    slideDir = direction
                                    outgoing = Triple(before, beforeTab, shownDepth - 1); outgoingIsTab = true
                                    pageShift.snapTo(when (motion) { TabMotion.Slide -> direction * pageWidth; TabMotion.Rise -> pageHeight; TabMotion.Drop -> 0f })
                                    shownTop = stack.lastOrNull(); shownDepth = depth; shownTab = tab
                                    pageShift.animateTo(if (motion == TabMotion.Drop) pageHeight else 0f, spring)
                                    outgoing = null; outgoingIsTab = false
                                    pageShift.snapTo(0f)
                                    runningTabMotion = TabMotion.Slide
                                }
                                depth > shownDepth -> {
                                    outgoing = null
                                    pageShift.snapTo(pageWidth)
                                    shownTop = stack.lastOrNull(); shownDepth = depth
                                    pageShift.animateTo(0f, spring)
                                }
                                depth < shownDepth && swipedOff -> {
                                    swipedOff = false
                                    shownTop = stack.lastOrNull(); shownDepth = depth
                                }
                                depth < shownDepth && before != null -> {
                                    outgoing = Triple(before, tab, shownDepth - 1); outgoingIsTab = false
                                    pageShift.snapTo(0f)
                                    shownTop = stack.lastOrNull(); shownDepth = depth
                                    pageShift.animateTo(pageWidth, spring)
                                    outgoing = null
                                    pageShift.snapTo(0f)
                                }
                                else -> { shownTop = stack.lastOrNull(); shownDepth = depth; shownTab = tab }
                            }
                        }
                        // The key a page keeps its scroll and other saved state under, so the page under the top one,
                        // and a page Back returns to, come back where they were left.
                        fun stateKey(page: IosPage?, pageTab: IosTab, index: Int) = "${pageTab.ordinal}/$index/${page?.hashCode() ?: 0}"
                        @Composable
                        fun Page(page: IosPage?, pageTab: IosTab, index: Int) {
                            key(stateKey(page, pageTab, index)) {
                                pageStates.SaveableStateProvider(stateKey(page, pageTab, index)) { renderPage(page, pageTab) }
                            }
                        }
                        val moving by remember { derivedStateOf { pageShift.value > 0.5f || pageShift.value < -0.5f } }
                        when {
                            // A tab switch: the two tabs side by side, the new one coming in from its side of the bar.
                            tabChange || outgoingIsTab -> {
                                val out = if (tabChange) Triple(shownTop, shownTab, shownDepth - 1) else outgoing
                                // On the first frame the effect has not run yet: which motion it will be is read here.
                                val motion = if (tabChange) tabMotion(from = shownTab, to = tab) else runningTabMotion
                                val incoming: @Composable () -> Unit = { Page(stack.lastOrNull(), tab, stack.size - 1) }
                                val leavingTab: @Composable () -> Unit = { if (out != null) Page(out.first, out.second, out.third) }
                                when (motion) {
                                    TabMotion.Slide -> {
                                        Box(Modifier.fillMaxSize().graphicsLayer {
                                            translationX = if (tabChange) 0f else pageShift.value - slideDir * pageWidth
                                        }) { leavingTab() }
                                        Box(Modifier.fillMaxSize().graphicsLayer {
                                            translationX = if (tabChange) tabDirection * pageWidth else pageShift.value
                                        }.background(windowBackground)) { incoming() }
                                    }
                                    // Search comes up over the screen it was opened from, which stays put and dims.
                                    TabMotion.Rise -> {
                                        Box(Modifier.fillMaxSize()) {
                                            leavingTab()
                                            Box(Modifier.fillMaxSize().graphicsLayer {
                                                val y = if (tabChange) pageHeight else pageShift.value
                                                alpha = 0.3f * (1f - y / pageHeight)
                                            }.background(Color.Black))
                                        }
                                        Box(Modifier.fillMaxSize().graphicsLayer {
                                            translationY = if (tabChange) pageHeight else pageShift.value
                                        }.background(windowBackground)) { incoming() }
                                    }
                                    // And goes back down, uncovering the tab chosen.
                                    TabMotion.Drop -> {
                                        Box(Modifier.fillMaxSize()) {
                                            incoming()
                                            Box(Modifier.fillMaxSize().graphicsLayer {
                                                val y = if (tabChange) 0f else pageShift.value
                                                alpha = 0.3f * (1f - y / pageHeight)
                                            }.background(Color.Black))
                                        }
                                        Box(Modifier.fillMaxSize().graphicsLayer {
                                            translationY = if (tabChange) 0f else pageShift.value
                                        }.background(windowBackground)) { leavingTab() }
                                    }
                                }
                            }
                            else -> {
                                val leavingEntry = outgoing ?: if (pendingPop) Triple(shownTop, tab, shownDepth - 1) else null
                                val leaving = leavingEntry?.first
                                val front = leaving ?: stack.lastOrNull()
                                val frontIndex = leavingEntry?.third ?: (stack.size - 1)
                                val atRest = !moving && !pendingPush && leaving == null
                                if (!atRest) {
                                    val under = if (leaving != null) stack.lastOrNull() else stack.getOrNull(stack.size - 2)
                                    val underIndex = if (leaving != null) stack.size - 1 else stack.size - 2
                                    Box(Modifier.fillMaxSize().graphicsLayer {
                                        val shift = if (pendingPush) pageWidth else pageShift.value
                                        translationX = (shift - pageWidth) * 0.3f
                                    }) {
                                        Page(under, tab, underIndex)
                                        Box(Modifier.fillMaxSize().graphicsLayer {
                                            val shift = if (pendingPush) pageWidth else pageShift.value
                                            alpha = 0.25f * (1f - shift / pageWidth)
                                        }.background(Color.Black))
                                    }
                                }
                                Box(Modifier.fillMaxSize().graphicsLayer {
                                    translationX = if (pendingPush) pageWidth else pageShift.value
                                }.then(if (atRest) Modifier else Modifier.background(windowBackground))) {
                                    Page(front, tab, frontIndex)
                                }
                            }
                        }
                        // iOS's back swipe: a drag rightwards from the left edge leaves the page, as UINavigationController's
                        // would. Pages are a Compose stack here, so there was no back gesture at all (#18).
                        if (stack.isNotEmpty()) Box(
                            Modifier.align(Alignment.CenterStart).fillMaxHeight().width(20.dp)
                                .pointerInput(stack.size) {
                                    var dragged = 0f
                                    fun settleBack() { scope.launch { pageShift.animateTo(0f, spring(dampingRatio = 1f, stiffness = 600f)) } }
                                    detectHorizontalDragGestures(
                                        onDragStart = { dragged = 0f },
                                        onDragEnd = {
                                            if (dragged > 72.dp.toPx()) scope.launch {
                                                // Off to the right with the finger's momentum, then the page under it.
                                                pageShift.animateTo(pageWidth, tween(160))
                                                focusManager.clearFocus()
                                                swipedOff = true
                                                stack = stack.dropLast(1)
                                                pageShift.snapTo(0f) // the page under it is already in place
                                            } else settleBack()
                                        },
                                        onDragCancel = { dragged = 0f; settleBack() },
                                    ) { change, amount ->
                                        change.consume()
                                        dragged += amount
                                        scope.launch { pageShift.snapTo(dragged.coerceAtLeast(0f)) }
                                    }
                                },
                        )
                    }
                    // AutoMix's artwork transition in the docked mini player, owned here where the queue is known.
                    val miniAutoMixArtwork = rememberMiniAutoMixArtwork(song, player.queue, player.index)
                    CompositionLocalProvider(LocalMiniAutoMixArtwork provides miniAutoMixArtwork) {
                    if (duo.active) song?.let { current ->
                        GlassMiniPlayer(
                            song = current,
                            isPlaying = player.isPlaying,
                            isLoading = player.isLoading,
                            onPlayPause = player::togglePlayPause,
                            onNext = player::next,
                            onPrevious = player::previous,
                            onExpand = sheetMotion::open,
                            dock = playerDock,
                            pull = sheetMotion,
                            controlsLocked = com.music.laya.data.listentogether.ListenTogether.state.collectAsState().value.controlsLocked,
                            onDismissPlayer = {
                                if (player.song?.queueEntryId == song?.queueEntryId) { player.stopAndDismiss(); nowPlayingOpen = false }
                            },
                            // Stops short of the tab rail at the foot of the status strip, as BitChord's does, and on a
                            // wide (unfolded, sideways) window sits centred in the room left of it at the usual 640 pt
                            // rather than against the left edge.
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .padding(start = if (duo.railOnRight) 0.dp else duo.strip.dp, end = if (duo.railOnRight) duo.strip.dp else 0.dp)
                                .widthIn(max = 640.dp).fillMaxWidth().onSizeChanged {
                                barHeight = with(density) { it.height.toDp() }
                            },
                        )
                    }
                    if (duo.active && song == null) SideEffect { barHeight = 0.dp }
                    if (!duo.active) GlassNavBar(
                        tabs = tabs,
                        selectedIndex = selectedTabIndex,
                        onTabSelected = ::selectTab,
                        scrollConnection = navBarScroll,
                        song = song,
                        isPlaying = player.isPlaying,
                        isLoading = player.isLoading,
                        onPlayPause = player::togglePlayPause,
                        onNext = player::next,
                        onPrevious = player::previous,
                        onExpand = sheetMotion::open,
                        dock = playerDock,
                        pull = sheetMotion,
                        controlsLocked = com.music.laya.data.listentogether.ListenTogether.state.collectAsState().value.controlsLocked,
                        onDismissPlayer = {
                            if (player.song?.queueEntryId == song?.queueEntryId) { player.stopAndDismiss(); nowPlayingOpen = false }
                        },
                        // Same 640pt envelope as BitChord's floating mini player; cap the
                        // whole shared bar so expanded and inline states stay centred together.
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .widthIn(max = 640.dp).fillMaxWidth().onSizeChanged {
                                barHeight = with(density) { it.height.toDp() }
                            },
                    )
                    }

                    AnimatedVisibility(
                        visible = !onboardingComplete,
                        enter = EnterTransition.None,
                        exit = slideOutVertically { it },
                    ) {
                        OnboardingScreen(
                            signedIn = signedIn,
                            initialName = "",
                            onNameChosen = {}, // Phase 6: Listen Together nickname
                            onSignIn = { loginGate = true },
                            onFinish = AppSettings::setOnboardingComplete,
                            beforeName = if (proxyWelcomeDone) null else { next ->
                                IosProxyWelcome { proxyWelcomeDone = true; next() }
                            },
                        )
                    }

                    if (loginGate) androidx.compose.material3.AlertDialog(
                        onDismissRequest = { loginGate = false },
                        title = { Text(iosText("로그인", "Sign in")) },
                        text = { TextButton(onClick = { loginGate = false; showWireGuardSheet = true }) { Text(iosText("WireGuard / 프록시 설정", "WireGuard / proxy settings")) } },
                        confirmButton = { TextButton(onClick = { if (IosNative.host?.proxyReady() != false) { loginGate = false; showLogin = true } else catalogProxyNotice = IosCatalogProxyChange.RestartRequired }) { Text(iosText("Google 로그인", "Google sign-in")) } },
                        dismissButton = { TextButton(onClick = { loginGate = false }) { Text(iosText("취소", "Cancel")) } },
                    )
                    catalogProxyNotice?.let { notice ->
                        val needsSetup = notice == IosCatalogProxyChange.NeedsSetup
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { catalogProxyNotice = null },
                            title = { Text(
                                if (needsSetup) iosText("프록시 연결 설정", "Set up a proxy connection")
                                else iosText("앱 재시작 필요", "Restart required"),
                            ) },
                            text = { Text(
                                when {
                                    needsSetup -> iosText(
                                        "목록을 프록시로 불러오려면 WireGuard 프로필을 가져오거나 프록시 서버를 저장하세요.",
                                        "Import a WireGuard profile or save a proxy server to load lists through it.",
                                    )
                                    proxyMode == IosAppProxyMode.ListsOnly -> iosText(
                                        "Laya를 완전히 닫았다가 다시 열면 목록을 프록시로 불러옵니다.",
                                        "Fully close and reopen Laya to load lists through the proxy.",
                                    )
                                    proxyMode == IosAppProxyMode.AllTraffic -> iosText(
                                        "Laya를 완전히 닫았다가 다시 열면 모든 요청이 프록시를 거칩니다.",
                                        "Fully close and reopen Laya to send everything through the proxy.",
                                    )
                                    else -> iosText(
                                        "Laya를 완전히 닫았다가 다시 열면 앱 프록시가 꺼집니다.",
                                        "Fully close and reopen Laya to turn off the app proxy.",
                                    )
                                },
                            ) },
                            confirmButton = {
                                TextButton(onClick = {
                                    catalogProxyNotice = null
                                    if (needsSetup) IosNative.host?.showProxy() else IosNative.host?.quitApp()
                                }) { Text(if (needsSetup) iosText("프록시 설정", "Proxy settings") else iosText("앱 종료", "Quit app")) }
                            },
                            dismissButton = {
                                TextButton(onClick = { catalogProxyNotice = null }) { Text(iosText("나중에", "Later")) }
                            },
                        )
                    }
                    if (showLanguage) IosLanguagePicker { showLanguage = false }
                    if (proxyCrashNotice) androidx.compose.material3.AlertDialog(
                        onDismissRequest = { proxyCrashNotice = false },
                        title = { Text(iosText("프록시를 껐어요", "The proxy was turned off")) },
                        text = { Text(iosText(
                            "프록시를 켠 채로 앱이 연달아 꺼져서, 앱을 쓸 수 있게 프록시를 껐어요. 서버 주소와 포트, 계정을 확인한 뒤 다시 켜 주세요.",
                            "The app kept closing at launch with the proxy on, so the proxy was turned off. Check the server, port and account, then turn it on again.",
                        )) },
                        confirmButton = { TextButton(onClick = { proxyCrashNotice = false; showConnectionSetup = true }) { Text(iosText("연결 설정", "Connection settings")) } },
                        dismissButton = { TextButton(onClick = { proxyCrashNotice = false }) { Text(iosText("닫기", "Close")) } },
                    )
                    if (showWireGuardSheet) IosWireGuardImportSheet(
                        onDismiss = {
                            showWireGuardSheet = false
                            native?.let { proxyMode = it.savedProxyMode() }
                        },
                    )
                    // The connection step of the welcome, opened over the app from settings.
                    if (showConnectionSetup) {
                        Box(
                            Modifier.fillMaxSize()
                                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF1C1C1E), Color.Black)))
                                .pointerInput(Unit) {}
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(horizontal = 24.dp),
                        ) {
                            Column(Modifier.fillMaxSize()) {
                                Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                    androidx.compose.material3.IconButton(onClick = {
                                        showConnectionSetup = false
                                        native?.let { proxyMode = it.savedProxyMode() }
                                    }) {
                                        androidx.compose.material3.Icon(
                                            Icons.AutoMirrored.Rounded.ArrowBack, iosText("닫기", "Close"), tint = Color.White,
                                        )
                                    }
                                }
                                IosProxyWelcome(autoContinue = false) {
                                    showConnectionSetup = false
                                    native?.let { proxyMode = it.savedProxyMode() }
                                }
                            }
                        }
                    }
                    menuSong?.let { held ->
                        val pinnedOriginals by IosOriginalVersion.pinned.collectAsState()
                        val logShareError = iosText("재생 로그를 공유할 수 없어요", "Could not share the playback log")
                        // As Android's menu: a row from search, recents or a feed is looked up as the menu opens.
                        var menuLinks by remember(held.videoId, held.isRegularYouTube) { mutableStateOf<Song?>(null) }
                        LaunchedEffect(held.videoId, held.isRegularYouTube, regularYouTube) {
                            if (!regularYouTube && !held.isRegularYouTube && held.needsLinks()) menuLinks = YtMusicRepository.trackLinks(held.videoId).getOrNull()
                        }
                        val m = remember(held, menuLinks) { held.withLinks(menuLinks) }
                        IosSongMenu(
                            song = m,
                            onDismiss = { menuSong = null },
                            playlistOwned = m.playbackSourceId?.let { playlistOwnership[it] },
                            onCollectionChanged = {
                                scope.launch { loadLibrary() }
                                val current = stack.lastOrNull() as? IosPage.Detail
                                if (current != null) scope.launch {
                                    val updated = loadDetailWithOwnership(current.page)
                                    stack = stack.map { if (it === current) IosPage.Detail(updated) else it }
                                }
                            },
                            onPlayNext = { player.playNext(m) },
                            onAddToQueue = { player.addToQueue(m) },
                            onStartRadio = if (m.isRegularYouTube) null else ({ startRadio(m) }),
                            // Pushed over whatever is under the player, which closes so the page is seen.
                            onOpenAlbum = { sheetMotion.close(); openDetail(it, m.albumName ?: m.title, m.artist, m.thumbnailUrl, BrowseType.ALBUM) },
                            onOpenArtist = { openSongArtist(m, it, m.artist) },
                            liked = if (signedIn && !m.isRegularYouTube) isLiked(m.videoId) else null,
                            onToggleLike = { toggleLike(m.videoId) },
                            disliked = if (signedIn && !m.isRegularYouTube) isDisliked(m.videoId) else null,
                            onToggleDislike = { toggleDislike(m.videoId) },
                            onAddToPlaylist = if (signedIn && !m.isRegularYouTube) ({ playlistTarget = m }) else null,
                            onSongInfo = { infoTarget = m },
                            onRemoveFromHistory = if (menuFromHistory && YtMusicRepository.canRemoveFromHistory(m.videoId)) {
                                { removeFromHistory(listOf(m)) }
                            } else null,
                            // Android: sleep timer and Copy log are the player menu's own rows.
                            sleepStatus = player.sleepMinutes?.let { "$it min" } ?: if (player.sleepAfterTrack) "End of track" else null,
                            onSleepTimer = if (nowPlayingOpen) ({ sleepPicker = true }) else null,
                            onRevertToOriginal = if (player.allowsAddons(m) && nowPlayingOpen && m.videoId == song?.videoId && player.playingFromSource &&
                                m.videoId !in pinnedOriginals && IosDownloads.fileUrl(m.videoId) == null
                            ) ({ player.revertToOriginal() }) else null,
                            onUpgradeQuality = if (player.allowsAddons(m) && nowPlayingOpen && m.videoId == song?.videoId && IosDownloads.fileUrl(m.videoId) == null &&
                                (m.videoId in pinnedOriginals || (!player.playingFromSource && player.canSubstitute(m)))
                            ) ({ player.upgradeQuality() }) else null,
                            upgradeInProgress = player.upgrading,
                            onCopyLog = if (nowPlayingOpen) ({
                                scope.launch { IosPlayerHost.showMessage("Copied ${copyTrackLog(m)} log lines") }
                            }) else null,
                            onSharePlaybackLog = if (nowPlayingOpen && IosPlaybackLog.enabled) ({
                                if (!sharePlaybackLog(player.playbackLog.report(m))) {
                                    IosPlayerHost.showMessage(logShareError)
                                }
                            }) else null,
                        )
                    }
                    playlistTarget?.let { IosPlaylistPicker(it, onDismiss = { playlistTarget = null }, notify = IosPlayerHost::showMessage) }
                    queuePlaylistSongs?.let { IosPlaylistPicker(it, onDismiss = { queuePlaylistSongs = null }, notify = IosPlayerHost::showMessage) }
                    infoTarget?.let { IosSongInfoDialog(it, onDismiss = { infoTarget = null }) }
                    if (sleepPicker) IosSleepTimerDialog(player, onDismiss = { sleepPicker = false })
                    testSheet?.let { which ->
                        val haze = remember { dev.chrisbanes.haze.HazeState() }
                        if (which == "lyrics") com.music.laya.ui.player.LyricsShareSheetContent(haze, request = com.music.laya.ui.player.LyricsShareRequest(
                            song = Song(videoId = "dQw4w9WgXcQ", title = "Never Gonna Give You Up", artist = "Rick Astley", thumbnailUrl = null, fromAutoplay = false),
                            artworkUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                            lines = listOf(
                                com.music.laya.ui.player.LyricsShareLine("Never gonna give you up", null),
                                com.music.laya.ui.player.LyricsShareLine("Never gonna let you down", "Nunca te voy a abandonar"),
                                com.music.laya.ui.player.LyricsShareLine("", null, isGap = true),
                                com.music.laya.ui.player.LyricsShareLine("Never gonna run around and desert you", null),
                            ),
                        ), onDismiss = { testSheet = null })
                        else if (which == "output") com.music.laya.ui.player.AudioOutputSheet(haze, null, { testSheet = null }, { testSheet = "pipeline" }, {})
                        else IosAudioPipeline(haze) { testSheet = null }
                    }

                    if (nowPlayingOpen && song != null) {
                        val sheetState = remember {
                            SheetState(
                                skipPartiallyExpanded = true,
                                positionalThreshold = { with(density) { 56.dp.toPx() } },
                                velocityThreshold = { with(density) { 125.dp.toPx() } },
                                initialValue = if (sheetMotion.holding) SheetValue.Expanded else SheetValue.Hidden,
                                confirmValueChange = { value ->
                                    if (value == SheetValue.Hidden) { sheetMotion.close(); false } else true
                                },
                                skipHiddenState = false,
                            )
                        }
                        DisposableEffect(sheetState) {
                            sheetMotion.sheet = sheetState
                            playerDock.sheetOffset = sheetMotion::position
                            onDispose {
                                playerDock.sheetOffset = null
                                sheetMotion.onSheetGone()
                            }
                        }
                        ModalBottomSheet(
                            onDismissRequest = { nowPlayingOpen = false },
                            sheetState = sheetState,
                            scrimColor = Color.Transparent,
                            shape = PlayerSheetShape,
                            containerColor = Color.Transparent,
                            dragHandle = null,
                            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
                            sheetMaxWidth = Dp.Unspecified,
                        ) {
                            Box(
                                Modifier
                                    .offset { IntOffset(0, sheetMotion.contentOffsetPx()) }
                                    .drawBehind {
                                        val open = playerDock.openFraction()
                                        if (open > 0f && !(open >= 1f && playerDock.attached)) {
                                            val top = sheetMotion.position().takeUnless { it.isNaN() } ?: 0f
                                            drawRect(
                                                Color.Black.copy(alpha = PLAYER_SCRIM_ALPHA * open),
                                                Offset(0f, -top.toInt().toFloat()),
                                                Size(size.width, size.height),
                                            )
                                        }
                                    }
                                    .guardSheetFromContentTouches(sheetState)
                                    .onSizeChanged {
                                        playerDock.sheetTravel = it.height.toFloat()
                                        sheetMotion.laidOut = true
                                    },
                            ) {
                                CompositionLocalProvider(LocalPlayerDock provides playerDock) {
                                    BoxWithConstraints(Modifier.fillMaxSize()) {
                                        NowPlayingScreen(
                                        song = song,
                                        isPlaying = player.isPlaying,
                                        isLoading = player.isLoading,
                                        position = player.position,
                                        durationMs = player.durationMs,
                                        audioVersionSwitching = player.versionSwitching,
                                        onToggleVideo = toggleVersion,
                                        qualityUpgraded = false,
                                        queue = player.queue,
                                        queueIndex = player.index,
                                        hasPrevious = player.hasPrevious,
                                        hasNext = player.hasNext,
                                        repeatMode = repeat,
                                        shuffleEnabled = shuffle,
                                        autoplayEnabled = autoplay,
                                        signedIn = signedIn && !song.isRegularYouTube,
                                        accountName = account?.name,
                                        likeStatus = if (isLiked(song.videoId)) LikeStatus.LIKE else LikeStatus.INDIFFERENT,
                                        onToggleLike = { if (!song.isRegularYouTube) toggleLike(song.videoId) },
                                        onPlayPause = player::togglePlayPause,
                                        onNext = player::next,
                                        onPrevious = player::previous,
                                        onBlockedControl = {},
                                        onSeek = player::seekTo,
                                        onSeekFraction = player::seekFraction,
                                        onToggleShuffle = { player.setShuffle(!shuffle) },
                                        onCycleRepeat = player::cycleRepeat,
                                        onToggleAutoplay = { player.setAutoplay(!autoplay) },
                                        onJumpTo = player::jumpTo,
                                        onRemoveFromQueue = player::removeAt,
                                        onMoveInQueue = player::move,
                                        onClearQueue = player::clearUserQueue,
                                        queueActions = remember(player, signedIn) {
                                            QueueActions(
                                                remove = { player.removeEntries(it) },
                                                undo = { player.undoRemoval(it) },
                                                moveToUserQueue = { player.moveToUserQueue(it) },
                                                addToPlaylist = if (signedIn) ({ queuePlaylistSongs = it }) else null,
                                            )
                                        },
                                        onOpenMenu = { menuSong = song },
                                        onOpenAlbum = { id ->
                                            sheetMotion.close()
                                            openDetail(id, song.albumName.orEmpty(), song.artist, song.thumbnailUrl, BrowseType.ALBUM)
                                        },
                                        onOpenArtist = { id, name -> openSongArtist(song, id, name, fromPlayer = true) },
                                        onOpenPlaybackSource = {},
                                        onListenTogether = {
                                            sheetMotion.close()
                                            if (stack.lastOrNull() !== IosPage.ListenTogether) stack = stack + IosPage.ListenTogether
                                        },
                                        lyrics = lyrics,
                                        lyricsSource = lyricsSource,
                                        lyricsProviderStates = providerStates,
                                        onSelectLyricsProvider = ::selectProvider,
                                        lyricsUnavailable = lyricsChecked && lyrics == null,
                                        lyricsOffsetOpen = false,
                                        onDismissLyricsOffset = {},
                                        windowWidth = maxWidth,
                                        windowHeight = maxHeight,
                        )
                                    }
                                }
                            }
                        }
                    }
                    // Replay's stories cover the window (over the player too); the share sheet rises over them.
                    replayStory?.let { start ->
                        replay.summary?.takeUnless { it.isEmpty }?.let { summary ->
                            ReplayStories(
                                summary = summary,
                                start = start,
                                onClose = { replayStory = null },
                                onShare = { card -> replaySharePage = card; showReplayShare = true },
                                paused = showReplayShare,
                            )
                        }
                    }
                    if (showReplayShare) {
                        replay.summary?.takeUnless { it.isEmpty }?.let { summary ->
                            ModalBottomSheet(
                                onDismissRequest = { showReplayShare = false },
                                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                                containerColor = MaterialTheme.colorScheme.background,
                            ) {
                                ReplayShareSheet(
                                    summary = summary,
                                    holder = account?.name.orEmpty(),
                                    memberSince = replay.memberSince,
                                    page = replaySharePage,
                                    onDismiss = { showReplayShare = false },
                                )
                            }
                        }
                    }
                    if (showLogin) IosLoginScreen(onClose = { showLogin = false })
                    verifying?.let { (provider, configId) ->
                        IosLosslessVerifyScreen(provider, onClose = {
                            if (!provider.session.verified.value) SourceRegistry.setEnabled(configId, false)
                            verifying = null
                        })
                    }
                    reverifying?.let { (provider, configId) ->
                        IosLosslessVerifyScreen(provider, onClose = {
                            com.music.laya.data.sources.LosslessSource.reverifyFinished(configId, provider.session.verified.value)
                            reverifying = null
                            offerReverify() // the other provider, when both lapsed
                        })
                    }
                    if (showSpotifyLogin) IosSpotifyLoginScreen(onClose = { showSpotifyLogin = false })
                    if (showSpotifyImport) IosSpotifyImportDialog(
                        onImported = { id, name, count ->
                            IosPlayerHost.showMessage(name)
                            openDetail(id, name, "$count songs", null, BrowseType.PLAYLIST)
                        },
                        onDismiss = { showSpotifyImport = false },
                    )
                    if (editingPartyServer) IosPartyServerEditor(onDismiss = { editingPartyServer = false })
                    if (editingSignatureApi) IosSignatureApiEditor(onDismiss = { editingSignatureApi = false })
                }
                // Duo: the tabs stand in the status column's strip, at its foot level with the mini player (see
                // IosExpandedPhone), as BitChord's system tab bar does there; the content runs on underneath.
                if (duo.active && onboardingComplete && !nowPlayingOpen) Box(Modifier.fillMaxSize()) {
                    GlassTabRail(
                        tabs = tabs,
                        selectedIndex = selectedTabIndex,
                        onTabSelected = ::selectTab,
                        modifier = Modifier.align(if (duo.railOnRight) Alignment.BottomEnd else Alignment.BottomStart)
                            .windowInsetsPadding(com.music.laya.ui.components.floatingBarInsets)
                            .padding(
                                start = if (duo.railOnRight) 0.dp else ((duo.left.dp - 60.dp) / 2).coerceAtLeast(0.dp),
                                end = if (duo.railOnRight) ((duo.right.dp - 60.dp) / 2).coerceAtLeast(0.dp) else 0.dp,
                                bottom = 2.dp,
                            )
                            .width(60.dp),
                    )
                }
            }
        }
    }
}

/** Missing an album or artist page that [YtMusicRepository.trackLinks] can supply; a saved file has none to find. */
private fun Song.needsLinks() = localUri == null && videoId.isNotBlank() && (albumId == null || artistId == null)

/** Fills in the pages [extra] (this track's trackLinks answer) knows and this row doesn't. */
private fun Song.withLinks(extra: Song?): Song =
    if (extra == null || extra.videoId != videoId) this
    else copy(artistId = artistId ?: extra.artistId, albumId = albumId ?: extra.albumId, albumName = albumName ?: extra.albumName)

private enum class IosTab(val item: BottomTab) {
    Home(BottomTab("Home", Icons.Filled.Home)),
    Explore(BottomTab("Explore", Icons.Filled.Explore)),
    Radio(BottomTab("Radio", Icons.Filled.Radio)),
    Library(BottomTab("Library", Icons.Filled.LibraryMusic)),
    Search(BottomTab("Search", Icons.Filled.Search));

    val isDiscovery: Boolean get() = this == Explore || this == Radio
}

private enum class TabMotion { Slide, Rise, Drop }

private fun tabMotion(from: IosTab, to: IosTab): TabMotion = when {
    to == IosTab.Search -> TabMotion.Rise
    from == IosTab.Search -> TabMotion.Drop
    else -> TabMotion.Slide
}

/** Whether Home has loaded enough for the launch splash to open onto it (see ColdStartSplash's waitFor). */
internal object IosSplashGate {
    val ready = kotlinx.coroutines.flow.MutableStateFlow(false)
}

/** Longer than a tab switch's spring (stiffness 500, no bounce), so Search's field has settled in place. */
private const val SEARCH_FOCUS_AFTER_MS = 600L
