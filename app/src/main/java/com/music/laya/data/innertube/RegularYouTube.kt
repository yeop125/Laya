package com.music.laya.data.innertube

import com.music.laya.data.innertube.InnertubeParser
import com.music.laya.data.innertube.RegularYouTubeSearchHit
import com.music.laya.data.innertube.RegularYouTubeSearchRanking
import com.music.laya.data.innertube.StreamResolver
import com.music.laya.data.TrackLog
import com.music.laya.data.model.BrowseItem
import com.music.laya.data.model.BrowseType
import com.music.laya.data.model.durationMillis
import com.music.laya.data.model.SearchResult
import com.music.laya.data.model.ShelfItem
import com.music.laya.data.model.Song
import com.music.laya.data.sources.TrackMatcher
import com.music.laya.platform.currentTimeMillis
import com.music.laya.platform.normalizeNfkc
import com.music.laya.platform.catalogKtorClient
import com.music.laya.platform.ktorClient
import android.content.Context
import android.webkit.CookieManager
import com.music.laya.auth.AuthStore
import com.music.laya.auth.YouTubeProfile
import com.music.laya.data.Http
import com.music.laya.platform.sha1
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeClient
import com.metrolist.innertubex.models.YouTubeLocale
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.concurrent.Volatile

/** Ordinary YouTube search and public audio playback, independent of the YouTube Music account. */
internal object RegularYouTube {
    private fun deviceLocale(): java.util.Locale {
        val selected = java.util.Locale.getDefault()
        val region = selected.country.ifBlank {
            android.content.res.Resources.getSystem().configuration.locales[0]?.country.orEmpty()
        }.ifBlank { "US" }
        return java.util.Locale(selected.language.ifBlank { "en" }, region)
    }
    private val explicitIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val songs = java.util.concurrent.ConcurrentHashMap<String, Song>()
    private val played = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun register(song: Song) {
        songs[song.videoId] = song
        if (song.isRegularYouTube) explicitIds.add(song.videoId) else explicitIds.remove(song.videoId)
        if (songs.size > 500) songs.keys.firstOrNull { it != song.videoId }?.let { songs.remove(it); explicitIds.remove(it) }
    }
    fun shouldResolve(id: String) = com.music.laya.data.settings.IosCustomization.playbackMode.value.usesRegularYouTube || id in explicitIds
    suspend fun stream(id: String, ceiling: Int): StreamResolver.ExternalStream? {
        if (!shouldResolve(id)) return null
        val audio = resolve(songs[id] ?: Song(id, "", "", null), lowQuality = ceiling <= 64)
        if (played.size >= 64) played.keys.firstOrNull()?.let(played::remove)
        played[audio.url] = id
        return StreamResolver.ExternalStream(StreamResolver.Stream(audio.url, audio.kbps, audio.mime), audio.headers)
    }
    fun refused(url: String) { played.remove(url)?.let { discardAudio(it, url) } }
    private lateinit var authStore: AuthStore
    private lateinit var preferences: android.content.SharedPreferences
    fun install(context: Context, auth: AuthStore) {
        authStore = auth
        preferences = context.getSharedPreferences("regular_youtube", Context.MODE_PRIVATE)
    }
    data class Account(val youTubeCookie: String?, val activeProfile: YouTubeProfile?)
    private fun apiSid(cookie: String): String? {
        val values = cookie.split(';').associate { it.substringBefore('=').trim() to it.substringAfter('=', "") }
        return listOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID").firstNotNullOfOrNull { values[it]?.takeIf(String::isNotBlank) }
    }
    private fun observedClient(catalog: Boolean, onRoute: (String, String) -> Unit, config: io.ktor.client.HttpClientConfig<*>.() -> Unit): io.ktor.client.HttpClient {
        val base = if (catalog) Http.catalogClient else Http.client
        val observed = base.newBuilder().addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            onRoute(chain.request().url.encodedPath,
                if (chain.connection()?.route()?.proxy?.type() == java.net.Proxy.Type.DIRECT) "direct" else "proxy")
            response
        }.build()
        return io.ktor.client.HttpClient(io.ktor.client.engine.okhttp.OkHttp) {
            engine { preconfigured = observed }
            config()
        }
    }
    /** How far a near match's length may differ from the release's: an MV's intro or outro. */
    private const val NEAR_MATCH_SECONDS = 25
    private const val ORIGIN = "https://www.youtube.com"
    const val ARTIST_PREFIX = "youtube:artist:"
    private const val MAX_ALBUMS = 6
    private const val MAX_RESULTS = 30
    private const val MAX_RECORDING_CANDIDATES = 3
    private const val MAX_PREPARED_AUDIO = 32
    private const val PREPARED_AUDIO_SECONDS = 5 * 60L
    private const val UNKNOWN_EXPIRY_SECONDS = 60L
    private const val EXPIRY_MARGIN_SECONDS = 30L
    private val videoIdPattern = Regex("[A-Za-z0-9_-]{11}")

    @Volatile private var lastSearchRoute: String? = null
    private val catalogHttp = observedClient(catalog = true, onRoute = { path, route ->
        if (path == "/youtubei/v1/search") {
            lastSearchRoute = route
            TrackLog.d("Laya", "Regular YouTube route: catalog search network=$route")
        }
    }) {
        install(HttpTimeout) { requestTimeoutMillis = 12_000 }
    }
    const val LIBRARY_PLAYLISTS = "youtube:playlists"
    const val LIKED_MUSIC = "youtube:likes"
    private const val PLAYLIST_PREFIX = "youtube:playlist:"
    private val playlistIdPattern = Regex("[A-Za-z0-9_-]{2,128}")
    private val libraryHttp = observedClient(catalog = false, onRoute = { path, route ->
        val operation = if (path == "/youtubei/v1/browse") "library list" else "liked video metadata"
        TrackLog.d("Laya", "Regular YouTube route: $operation network=$route")
    }) {
        followRedirects = false
        install(HttpTimeout) { requestTimeoutMillis = 12_000 }
    }

    private val playerProfile = YouTubeClient.VISIONOS_0_1.copy(useMusicPlayerEndpoint = false)
    private val visitorLock = Mutex()
    private val playback = InnerTube(observedClient(catalog = false, onRoute = { path, route ->
        val operation = when (path) {
            "/youtubei/v1/player" -> "player URL"
            "/youtubei/v1/search" -> "current video lookup"
            "/youtubei/v1/browse" -> "official channel lookup"
            "/sw.js_data" -> "guest session"
            else -> null
        }
        if (operation != null) TrackLog.d("Laya", "Regular YouTube route: $operation network=$route")
    }) {
        install(HttpTimeout) { requestTimeoutMillis = 12_000 }
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true })
        }
    }).apply {
        val deviceLocale = deviceLocale()
        locale = YouTubeLocale(gl = deviceLocale.country, hl = deviceLocale.language)
    }

    data class Audio(
        val url: String, val length: Long, val kbps: Int, val mime: String, val profile: YouTubeClient,
        val channelId: String? = null, val channelName: String? = null,
    ) {
        val headers get() = mapOf(HttpHeaders.UserAgent to profile.userAgent)
    }

    private data class Resolved(val videoId: String, val audio: Audio)

    private data class Prepared(
        val resolved: Resolved,
        val lowQuality: Boolean,
        val reusableUntil: Long,
    )

    // Queue preloads and manual starts use the same cache. Update atomically so a failure on an
    // older URL does not invalidate a replacement already prepared for the same song.
    private val prepared = MutableStateFlow<Map<String, Prepared>>(emptyMap())

    // Song ID → the ID that actually played it (a blocked release's current upload or near match), kept across
    // launches. Capped: the oldest entries go once it grows past ALIAS_LIMIT.
    private const val ALIAS_KEY = "laya_regular_youtube_aliases"
    private const val ALIAS_LIMIT = 500

    private fun aliases(): Map<String, String> = runCatching {
        val saved = preferences.getString(ALIAS_KEY, null) ?: return emptyMap()
        Json.parseToJsonElement(saved).let { it as JsonObject }.mapValues { (_, value) -> (value as JsonPrimitive).content }
    }.getOrDefault(emptyMap())
    private fun writeAliases(aliases: Map<String, String>) {
        preferences.edit().putString(ALIAS_KEY, JsonObject(aliases.mapValues { JsonPrimitive(it.value) }).toString()).apply()
    }

    private fun savedAlias(songId: String): String? = aliases()[songId]?.takeIf(videoIdPattern::matches)

    private fun saveAlias(songId: String, playedId: String) {
        val next = (aliases() - songId).entries.toList().takeLast(ALIAS_LIMIT - 1).associate { it.key to it.value } + (songId to playedId)
        writeAliases(next)
    }

    private fun forgetAlias(songId: String) {
        writeAliases(aliases() - songId)
    }

    private fun artistKey(name: String): String = normalizeNfkc(name).lowercase().trim()
        .removeSuffix(" - topic").filter(Char::isLetterOrDigit)

    private suspend fun channelForArtist(song: Song, browseId: String?, name: String): String? {
        browseId?.takeIf(InnertubeParser::isYouTubeChannelId)?.let { return it }
        val key = artistKey(name).takeIf(String::isNotEmpty) ?: return null
        fun matches(author: String?) = author?.let(::artistKey) == key
        val cached = prepared.value[song.videoId]?.resolved
        cached?.audio?.takeIf { matches(it.channelName) }?.channelId?.let { return it }
        val id = (cached?.videoId ?: song.videoId).takeIf(videoIdPattern::matches)
        val channel = if (id == null) null else withTimeoutOrNull(3_000) {
            val visitor = visitorLock.withLock { playback.visitorData ?: playback.fetchFreshVisitorData() }
                ?: return@withTimeoutOrNull null
            val details = playerResponse(id, visitor).obj("videoDetails")
            details?.text("channelId")?.takeIf {
                InnertubeParser.isYouTubeChannelId(it) && details.text("videoId") == id && matches(details.text("author"))
            }
        }
        if (channel != null) return channel
        return searchHits(parseResponse(playback.search(YouTubeClient.WEB, query = name, setLogin = false)))
            .firstNotNullOfOrNull { hit ->
                hit.song.artistId?.takeIf { matches(hit.song.artist) && (hit.officialArtist || hit.musicVideoType == "ATV") }
            }
    }

    data class Artist(val id: String, val artwork: String?, val description: String?, val songs: List<Song>)

    suspend fun artist(song: Song, browseId: String?, name: String): Artist? {
        val id = channelForArtist(song, browseId, name) ?: return null
        val home = parseResponse(playback.browse(YouTubeClient.WEB, browseId = id, setLogin = false))
        val metadata = home.obj("metadata")?.obj("channelMetadataRenderer")
        val tabs = home["contents"]?.let(::objects).orEmpty().mapNotNull { it.obj("tabRenderer") }
        val videos = tabs.firstNotNullOfOrNull { tab ->
            val endpoint = tab.obj("endpoint")
            val path = endpoint?.obj("commandMetadata")?.obj("webCommandMetadata")?.text("url")
            endpoint?.obj("browseEndpoint")?.text("params")?.takeIf {
                path?.substringBefore('?')?.trimEnd('/')?.endsWith("/videos") == true && tab["content"] == null
            }
        }
        val uploads = if (videos == null) emptyList() else withTimeoutOrNull(4_000) {
            try {
                val page = parseResponse(playback.browse(YouTubeClient.WEB, browseId = id, params = videos, setLogin = false))
                channelVideos(page, id, name)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }.orEmpty()
        val songs = uploads.ifEmpty { channelVideos(home, id, name) }
        return Artist(id, thumbnail(metadata?.get("avatar")), metadata?.text("description"), songs)
    }

    private fun channelVideos(page: JsonObject, id: String, name: String): List<Song> {
        val contents = page["contents"] ?: return emptyList()
        return objects(contents).mapNotNull(InnertubeParser::parseWebVideoRow)
            .filter { it.durationMillis() > 0 && (it.artistId == null || it.artistId == id) }
            .distinctBy { it.videoId }.take(MAX_RESULTS)
            .map {
                // Some channel rows supply a view count as their only metadata.
                val (title, artist) = InnertubeParser.cleanVideoTitle(it.title, name)
                it.copy(title = title, artist = artist, artistId = id)
            }.toList()
    }

    suspend fun autoplay(seed: Song): List<Song> {
        val currentId = prepared.value[seed.videoId]?.resolved?.videoId ?: savedAlias(seed.videoId) ?: seed.videoId
        if (!videoIdPattern.matches(currentId)) return emptyList()
        val response = parseResponse(playback.next(YouTubeClient.WEB, videoId = currentId, playlistId = "RD$currentId"))
        val playlist = response.obj("contents")?.obj("twoColumnWatchNextResults")?.obj("playlist") ?: return emptyList()
        return objects(playlist).filter { it.obj("playlistPanelVideoRenderer") != null }
            .mapNotNull(InnertubeParser::parseWebVideoRow)
            .filter { it.videoId != currentId && it.videoId != seed.videoId && it.durationMillis() in 30_000L..900_000L }
            .distinctBy { it.videoId }.take(MAX_RESULTS).toList()
    }

    fun discardAudio(songId: String, url: String) {
        prepared.update { entries ->
            val entry = entries[songId]?.takeIf { it.resolved.audio.url == url }
            if (entry == null) entries else entries + (songId to entry.copy(reusableUntil = 0))
        }
    }

    private fun rememberAudio(songId: String, resolved: Resolved, lowQuality: Boolean) {
        val now = currentTimeMillis() / 1_000
        val expiry = Url(resolved.audio.url).parameters["expire"]?.toLongOrNull()
            ?.takeIf { it > EXPIRY_MARGIN_SECONDS }
        val reusableUntil = if (expiry == null) now + UNKNOWN_EXPIRY_SECONDS
            else minOf(now + PREPARED_AUDIO_SECONDS, expiry - EXPIRY_MARGIN_SECONDS)
        val entry = Prepared(resolved, lowQuality, reusableUntil)
        prepared.update { entries ->
            val updated = (entries - songId) + (songId to entry)
            if (updated.size > MAX_PREPARED_AUDIO) updated - updated.keys.first() else updated
        }
    }

    private data class Recording(val title: String, val author: String, val channel: String, val seconds: Int) {
        fun isSameRelease(other: Recording, expectedTitle: Set<String>): Boolean =
            channel == other.channel && author == other.author && seconds == other.seconds &&
                titleAliases(other.title) == expectedTitle

        /**
         * The same song by the same artist, not the same release: the title carries the release's (an MV's
         * "[MV]" or "Official Video" around it is fine), the uploader is the artist or their Topic channel, and the
         * length is within [NEAR_MATCH_SECONDS] (an MV's intro or outro).
         */
        fun isNearMatch(other: Recording, expectedTitle: Set<String>, artist: String): Boolean {
            val by = other.author.removeSuffix(" - Topic").trim()
            val sameArtist = channel == other.channel || by.equals(artist, ignoreCase = true) ||
                normalizeNfkc(by).lowercase().replace(" ", "") == normalizeNfkc(artist).lowercase().replace(" ", "")
            val sameSong = expectedTitle.all { part -> normalizeNfkc(other.title).lowercase().contains(part) }
            return sameArtist && sameSong && kotlin.math.abs(other.seconds - seconds) <= NEAR_MATCH_SECONDS
        }
    }

    // The same official title can list the Korean and English names in either order, with either name repeated.
    // Retain every distinct part, including edition marks such as "(Inst.)".
    private fun titleParts(title: String): List<String> =
        normalizeNfkc(title).split('(', ')', '[', ']').map { it.trim() }.filter { it.isNotEmpty() }

    private fun titleAliases(title: String): Set<String> =
        titleParts(title).map { it.lowercase() }.toSet()

    suspend fun search(query: String): List<SearchResult> = coroutineScope {
        // Albums come from the songs' own results plus a second "<query> album" search asked alongside, listed under
        // the songs; a slow or failed one leaves the songs as they are.
        val albums = async {
            try {
                withTimeoutOrNull(2_500L) { searchAlbums(query) }.orEmpty()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }
        val originalResponse = searchResponse(query)
        val original = searchHits(originalResponse)
        val followup = RegularYouTubeSearchRanking.followupQuery(query, original)
        val extra = if (followup == null) emptyList() else try {
            withTimeoutOrNull(1_500L) { searchHits(searchResponse(followup)) }.orEmpty()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        val tracks = RegularYouTubeSearchRanking.rank(query, original, extra).take(MAX_RESULTS)
            .map { SearchResult.Track(it.song) }
        val allAlbums = (albumsIn(originalResponse) + albums.await()).distinctBy { it.browseId }.take(MAX_ALBUMS)
        tracks + allAlbums.map { SearchResult.Browse(it) }
    }

    internal fun isLibraryPlaylist(id: String) = id == LIKED_MUSIC || id.startsWith(PLAYLIST_PREFIX)

    /** An album as YouTube itself keeps one: the release's auto-generated playlist (OLAK5uy_…), read without sign-in. */
    internal const val ALBUM_PREFIX = "ytalbum:"
    internal fun isAlbumPlaylist(id: String) = id.startsWith(ALBUM_PREFIX)

    /**
     * Albums for [query]: YouTube Music's album pages are blocked where its lists are, but every release also has a
     * public playlist on youtube.com (OLAK5uy_…), which plays and lists without a proxy or an account. youtube.com's
     * playlist filter leaves those out, so they come from a plain search for "<query> album": the album card at the
     * top and the album lockups in the results.
     */
    suspend fun searchAlbums(query: String): List<BrowseItem> = albumsIn(searchResponse("$query album"))

    private fun albumsIn(response: JsonObject): List<BrowseItem> {
        val albums = linkedMapOf<String, BrowseItem>()
        fun add(id: String?, rawTitle: String?, byline: String?, art: JsonElement?) {
            if (id == null || !id.startsWith("OLAK5uy_") || id in albums || rawTitle.isNullOrBlank()) return
            val artist = byline.orEmpty().removeSuffix(" - Topic").split(" • ").map { it.trim() }
                .lastOrNull { it.isNotEmpty() && it != "앨범" && !it.equals("Album", ignoreCase = true) }.orEmpty()
            val title = rawTitle.removePrefix("Album - ").removePrefix("앨범 - ")
            albums[id] = BrowseItem(
                browseId = ALBUM_PREFIX + id,
                title = InnertubeParser.cleanVideoTitle(title, artist).first,
                subtitle = artist,
                thumbnailUrl = thumbnail(art),
                type = BrowseType.ALBUM,
            )
        }
        fun visit(node: JsonElement, depth: Int) {
            if (depth > 40 || albums.size >= MAX_ALBUMS) return
            when (node) {
                is JsonObject -> {
                    val watchCard = node.obj("universalWatchCardRenderer")
                    val legacy = node.obj("playlistRenderer")
                    val card = node.obj("lockupViewModel")
                    when {
                        watchCard != null -> {
                            val header = watchCard.obj("header")?.obj("watchCardRichHeaderRenderer")
                            val hero = watchCard.obj("callToAction")?.obj("watchCardHeroVideoRenderer")
                            add(
                                id = hero?.obj("navigationEndpoint")?.obj("watchPlaylistEndpoint")?.text("playlistId"),
                                rawTitle = header?.label("title"),
                                byline = header?.label("subtitle"),
                                art = hero?.obj("heroImage")?.obj("singleHeroImageRenderer")?.get("thumbnail"),
                            )
                            watchCard.values.forEach { visit(it, depth + 1) }
                        }
                        legacy != null -> add(
                            id = legacy.text("playlistId"),
                            rawTitle = legacy.label("title"),
                            byline = legacy.label("shortBylineText") ?: legacy.label("longBylineText"),
                            art = legacy["thumbnails"] ?: legacy["thumbnail"],
                        )
                        card != null && card.text("contentId")?.startsWith("OLAK5uy_") == true -> {
                            val metadata = card.obj("metadata")?.obj("lockupMetadataViewModel")
                            add(
                                id = card.text("contentId"),
                                rawTitle = metadata?.obj("title")?.text("content"),
                                byline = metadata?.obj("metadata")?.obj("contentMetadataViewModel")?.array("metadataRows")
                                    ?.firstOrNull()?.let { it as? JsonObject }?.array("metadataParts")
                                    ?.firstOrNull()?.let { it as? JsonObject }?.obj("text")?.text("content"),
                                art = card["contentImage"],
                            )
                        }
                        else -> node.values.forEach { visit(it, depth + 1) }
                    }
                }
                is JsonArray -> node.forEach { visit(it, depth + 1) }
                else -> Unit
            }
        }
        visit(response, 0)
        return albums.values.toList()
    }

    /** An album's tracks from its youtube.com playlist, a page at a time; no account. */
    internal suspend fun albumTracks(id: String, next: String?): LibraryTracks {
        val playlistId = id.removePrefix(ALBUM_PREFIX)
        require(playlistIdPattern.matches(playlistId))
        val response = guestBrowse(browseId = if (next == null) "VL$playlistId" else null, continuation = next)
        val page = InnertubeParser.parseWebPlaylist(response)
        return LibraryTracks(page.songs, page.continuation, received = page.songs.size)
    }

    internal fun directPlaylistId(browseId: String): String? {
        if (!browseId.startsWith("VL")) return null
        val id = browseId.removePrefix("VL")
        return when {
            id == "LM" || id == "LL" -> LIKED_MUSIC
            id == "WL" || id.startsWith("RD") || id.startsWith("OLAK") -> null
            playlistIdPattern.matches(id) -> PLAYLIST_PREFIX + id
            else -> null
        }
    }

    val libraryDirect: Boolean
        get() = Http.proxyScope != com.music.laya.data.AppProxyScope.ALL ||
            Http.configuredRoute.kind == com.music.laya.data.AppProxyKind.DIRECT

    internal suspend fun libraryAccount(): Account {
        check(libraryDirect) {
            "Turn off the app proxy or use lists-only mode, then reopen Laya."
        }
        val session = authStore.activeSession ?: error("Sign in to YouTube first")
        val profile = session.profiles.firstOrNull { it.profileId == (authStore.activeProfileId ?: session.activeProfileId) }
        val saved = session.youTubeCookie?.takeIf { apiSid(it) == apiSid(session.cookie) && AuthStore.hasApiSid(it) }
        val webCookie = if (saved == null) withContext(Dispatchers.Main) {
            CookieManager.getInstance().getCookie(ORIGIN)
        } else null
        val cookie = saved ?: webCookie?.takeIf { apiSid(it) == apiSid(session.cookie) && AuthStore.hasApiSid(it) }
            ?: error("Sign in again to load your YouTube library.")
        return Account(cookie, profile)
    }

    private suspend fun accountRequest(
        account: Account,
        endpoint: String,
        field: String,
        value: String,
        language: String? = null,
        params: String? = null,
    ): JsonObject {
        val profile = YouTubeClient.WEB
        val channel = account.activeProfile
        val cookie = account.youTubeCookie ?: error("Sign in to YouTube again")
        val sid = apiSid(cookie) ?: error("Sign in to YouTube again")
        val now = currentTimeMillis() / 1_000
        val hash = sha1("$now $sid $ORIGIN".encodeToByteArray())
            .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        val locale = deviceLocale()
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", profile.clientName)
                    put("clientVersion", profile.clientVersion)
                    put("hl", language ?: locale.language)
                    locale.country?.let { put("gl", it) }
                }
                putJsonObject("user") {
                    channel?.dataSyncId?.let { put("onBehalfOfUser", it) }
                }
            }
            put(field, value)
            params?.let { put("params", it) }
        }
        val response = parseResponse(libraryHttp.post("$ORIGIN/youtubei/v1/$endpoint") {
            contentType(ContentType.Application.Json)
            parameter("prettyPrint", "false")
            header(HttpHeaders.UserAgent, profile.userAgent)
            header("Origin", ORIGIN)
            header("X-Origin", ORIGIN)
            header("Referer", "$ORIGIN/")
            header("X-YouTube-Client-Name", "1")
            header("X-YouTube-Client-Version", profile.clientVersion)
            header("X-Goog-AuthUser", channel?.authUser ?: "0")
            channel?.pageId?.let { header("X-Goog-PageId", it) }
            header("X-Youtube-Bootstrap-Logged-In", "true")
            header(HttpHeaders.Cookie, cookie)
            header(HttpHeaders.Authorization, "SAPISIDHASH ${now}_$hash")
            setBody(body.toString())
        })
        check(response.obj("responseContext")?.obj("mainAppWebResponseContext")?.text("loggedOut") != "true") {
            "Sign in to YouTube again"
        }
        return response
    }

    private fun JsonObject.browseContent(): JsonElement =
        this["contents"] ?: this["onResponseReceivedActions"] ?: this["onResponseReceivedEndpoints"]
        ?: this["continuationContents"] ?: error("YouTube did not return a playlist")

    private fun objects(node: JsonElement, depth: Int = 0): Sequence<JsonObject> = sequence {
        if (depth > 32) return@sequence
        when (node) {
            is JsonObject -> {
                yield(node)
                for (value in node.values) yieldAll(objects(value, depth + 1))
            }
            is JsonArray -> for (value in node) yieldAll(objects(value, depth + 1))
            else -> Unit
        }
    }

    private fun thumbnail(node: JsonElement?): String? = node?.let {
        objects(it).mapNotNull { picture -> picture.text("url")?.takeIf { url -> url.startsWith("https://") } }
            .lastOrNull()
    }

    private fun playlistCards(content: JsonElement): Sequence<ShelfItem> = objects(content).mapNotNull { row ->
        val legacy = row.obj("gridPlaylistRenderer") ?: row.obj("playlistRenderer") ?: row.obj("compactPlaylistRenderer")
        val card = row.obj("lockupViewModel")
            ?.takeIf { it.text("contentType") == "LOCKUP_CONTENT_TYPE_PLAYLIST" }
        val endpoint = legacy?.obj("navigationEndpoint")
        val id = legacy?.text("playlistId") ?: card?.text("contentId")
            ?: endpoint?.obj("watchEndpoint")?.text("playlistId")
            ?: endpoint?.obj("watchPlaylistEndpoint")?.text("playlistId")
            ?: endpoint?.obj("browseEndpoint")?.text("browseId")?.takeIf { it.startsWith("VL") }?.removePrefix("VL")
        val browseId = id?.let { directPlaylistId("VL$it") }?.takeUnless { it == LIKED_MUSIC }
            ?: return@mapNotNull null
        val metadata = card?.obj("metadata")?.obj("lockupMetadataViewModel")
        val title = legacy?.label("title") ?: metadata?.obj("title")?.text("content") ?: return@mapNotNull null
        ShelfItem(
            title = title,
            subtitle = legacy?.label("videoCountText") ?: legacy?.label("shortBylineText").orEmpty(),
            thumbnailUrl = thumbnail(legacy?.get("thumbnail") ?: legacy?.get("thumbnails") ?: card?.get("contentImage")),
            videoId = null,
            browseId = browseId,
        )
    }

    internal suspend fun accountPlaylists(onPage: (List<ShelfItem>) -> Unit = {}): List<ShelfItem> {
        val account = libraryAccount()
        val first = accountRequest(account, "browse", "browseId", "FEplaylist_aggregation", language = "en").browseContent()
        val cards = linkedMapOf<String?, ShelfItem>()

        suspend fun readPages(firstPage: JsonElement) {
            var page = firstPage
            val visited = mutableSetOf<String>()
            while (true) {
                val before = cards.size
                playlistCards(page).forEach { cards.getOrPut(it.browseId) { it } }
                if (cards.size != before) onPage(cards.values.toList())
                val next = InnertubeParser.continuationToken(page)?.takeIf(visited::add) ?: break
                page = accountRequest(account, "browse", "continuation", next, language = "en").browseContent()
            }
        }

        try {
            readPages(first)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (cards.isEmpty()) throw failure
            TrackLog.w("Laya", "Regular YouTube: playlist continuation could not be loaded (${failure::class.simpleName})")
        }
        // When YouTube offers a Saved filter, follow its own endpoint as some versions of
        // the default collection only include the playlists the account created.
        val saved = objects(first).mapNotNull { it.obj("chipCloudChipRenderer") }
            .firstOrNull { it.label("text").equals("Saved", ignoreCase = true) && it.text("isSelected") != "true" }
        val token = saved?.let { objects(it).firstNotNullOfOrNull { entry -> entry.obj("continuationCommand")?.text("token") } }
        val browse = saved?.let { objects(it).firstNotNullOfOrNull { entry -> entry.obj("browseEndpoint") } }
        val savedBrowseId = browse?.text("browseId")?.takeIf { it == "FEplaylist_aggregation" }
        try {
            when {
                token != null -> readPages(accountRequest(account, "browse", "continuation", token, language = "en").browseContent())
                savedBrowseId != null && browse.text("params") != null -> {
                    readPages(accountRequest(
                        account, "browse", "browseId", savedBrowseId, language = "en", params = browse.text("params"),
                    ).browseContent())
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            if (cards.isEmpty()) throw failure
            TrackLog.w("Laya", "Regular YouTube: saved playlists could not be loaded (${failure::class.simpleName})")
        }
        return cards.values.toList()
    }

    /** Same catalogue + music-only + filtered liked-videos merge as the iOS beta. */
    suspend fun allLibrarySongs(id: String, onPage: (List<Song>) -> Unit = {}): List<Song> {
        val likes = id == LIKED_MUSIC || id == com.music.laya.data.YtMusicRepository.LIKED_MUSIC
        val songs = mutableListOf<Song>()
        val ids = mutableSetOf<String>()
        val recordings = mutableSetOf<String>()
        fun songKey(song: Song): String {
            fun squash(value: String) = value.lowercase().removeSuffix(" - topic").filter(Char::isLetterOrDigit)
            return squash(song.title) + "|" + squash(song.artist.substringBefore(',').substringBefore('&'))
        }
        suspend fun collect(fetch: suspend (String?) -> LibraryTracks) {
            val seen = mutableSetOf<String>()
            var token: String? = null
            do {
                val page = fetch(token)
                val added = page.songs.filter { !likes || ids.add(it.videoId) && recordings.add(songKey(it)) }
                added.forEach(::register)
                songs += added
                if (added.isNotEmpty()) onPage(songs.toList())
                token = page.next?.takeIf(seen::add)
            } while (token != null)
        }
        suspend fun attempt(fetch: suspend (String?) -> LibraryTracks): Boolean = try {
            collect(fetch); true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { false }
        if (isAlbumPlaylist(id)) {
            collect { albumTracks(id, it) }
            return songs
        }
        if (!likes) {
            val account = libraryAccount()
            collect { accountPlaylistTracks(account, id, it, emptySet()) }
            return songs
        }
        suspend fun catalogLikes() = attempt { token ->
            val page = (if (token == null) com.music.laya.data.YtMusicRepository.browseSongs(com.music.laya.data.YtMusicRepository.LIKED_MUSIC)
                else com.music.laya.data.YtMusicRepository.moreSongs(token)).getOrThrow()
            LibraryTracks(page.songs.map { it.copy(isRegularYouTube = true) }, page.continuation)
        }
        val account = try { libraryAccount() } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { null }
        suspend fun directLikes() = account != null && attempt { accountMusicLikes(account, it) }
        var loaded = if (account != null && Http.proxyScope == com.music.laya.data.AppProxyScope.OFF) coroutineScope {
            val catalog = async { catalogLikes() }
            val direct = directLikes()
            catalog.await() || direct
        } else {
            val catalog = catalogLikes()
            directLikes() || catalog
        }
        if (account != null && songs.size <= 1) {
            loaded = attempt { accountPlaylistTracks(account, LIKED_MUSIC, it, ids.toSet()) } || loaded
        }
        check(loaded) { "Sign in again to load your YouTube library." }
        return songs
    }

    internal data class LibraryTracks(
        val songs: List<Song>,
        val next: String?,
        val received: Int = songs.size,
    )

    /** youtube.com's "Show unavailable videos" view of a playlist (`wgYCCAA=`). */
    private const val SHOW_UNAVAILABLE = "wgYCCAA="

    internal suspend fun accountMusicLikes(account: Account, next: String?): LibraryTracks {
        // youtube.com hides a playlist's unavailable videos unless asked ("Show unavailable videos"): the liked
        // songs YouTube itself won't play here (I DONT CARE, 연애소설, Orbit Pop…) were left out, though Tidal or
        // Qobuz can play them. The continuation keeps the same view.
        val response = if (next == null) accountRequest(account, "browse", "browseId", "VLLM", params = SHOW_UNAVAILABLE)
            else accountRequest(account, "browse", "continuation", next)
        InnertubeParser.parsePlaylistShelf(response)?.let { shelf ->
            return LibraryTracks(shelf.songs.map { it.copy(isRegularYouTube = true) }, shelf.continuation)
        }
        val page = InnertubeParser.parseWebPlaylist(response)
        return LibraryTracks(page.songs, page.continuation)
    }

    internal suspend fun accountPlaylistTracks(
        account: Account,
        id: String,
        next: String?,
        knownMusic: Set<String>,
    ): LibraryTracks {
        val likes = id == LIKED_MUSIC
        val playlistId = if (likes) "LL" else id.removePrefix(PLAYLIST_PREFIX)
        require(playlistIdPattern.matches(playlistId))
        val response = if (next == null) accountRequest(account, "browse", "browseId", "VL$playlistId")
            else accountRequest(account, "browse", "continuation", next)
        val page = InnertubeParser.parseWebPlaylist(response)
        val songs = page.songs
        if (likes) TrackLog.d(
            "Laya", "Regular YouTube likes page: rows=${page.videoRows} parsed=${songs.size} more=${page.continuation != null}",
        )
        val music = if (likes) coroutineScope {
            val limit = kotlinx.coroutines.sync.Semaphore(6)
            songs.filterNot { it.videoId in knownMusic }.map { song ->
                async {
                    if (song.artist.endsWith(" - Topic", ignoreCase = true)) return@async song
                    limit.acquire()
                    try {
                        song.takeIf { checkMusicMetadata(account, song.videoId) }
                    } finally {
                        limit.release()
                    }
                }
            }.awaitAll().filterNotNull()
        } else songs
        if (likes) TrackLog.d("Laya", "Regular YouTube likes: received=${songs.size} music=${music.size} more=${page.continuation != null}")
        return LibraryTracks(music, page.continuation, received = songs.size)
    }

    private fun musicMetadata(response: JsonObject): Boolean? {
        val details = response.obj("videoDetails")
        val category = response.obj("microformat")?.obj("playerMicroformatRenderer")?.text("category")
        val type = details?.text("musicVideoType")
        return when {
            type == "MUSIC_VIDEO_TYPE_ATV" || type == "MUSIC_VIDEO_TYPE_OMV" -> true
            details?.text("author")?.endsWith(" - Topic", ignoreCase = true) == true -> true
            category != null -> category.equals("Music", ignoreCase = true)
            else -> null
        }
    }

    private suspend fun checkMusicMetadata(account: Account, videoId: String): Boolean {
        try {
            val result = withTimeoutOrNull(2_500) { accountRequest(account, "player", "videoId", videoId, language = "en") }
            result?.let(::musicMetadata)?.let { return it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Some public media metadata is only present when using the playback client.
        }
        return try {
            withTimeoutOrNull(2_000) {
                val visitor = visitorLock.withLock { playback.visitorData ?: playback.fetchFreshVisitorData() }
                visitor?.let { musicMetadata(playerResponse(videoId, it)) }
            } == true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private fun searchHits(response: JsonObject): List<RegularYouTubeSearchHit> {
        val contents = response["contents"] ?: error("YouTube search did not return results")
        val tracks = linkedMapOf<String, RegularYouTubeSearchHit>()
        fun collect(element: JsonElement, depth: Int) {
            if (depth > 32 || tracks.size >= MAX_RESULTS) return
            when (element) {
                is JsonObject -> {
                    val video = element.obj("videoRenderer")
                    if (video == null) {
                        element.values.forEach { collect(it, depth + 1) }
                    } else {
                        val id = video.text("videoId")?.takeIf(videoIdPattern::matches) ?: return
                        val title = video.label("title") ?: return
                        val duration = video.label("lengthText") ?: return
                        val byline = video.obj("ownerText") ?: video.obj("shortBylineText")
                        val thumbnail = video.obj("thumbnail")?.array("thumbnails")?.lastOrNull() as? JsonObject
                        val (cleanTitle, cleanArtist) = InnertubeParser.cleanVideoTitle(
                            title, video.label("ownerText") ?: video.label("shortBylineText").orEmpty(),
                        )
                        val song = Song(
                            videoId = id,
                            title = cleanTitle,
                            artist = cleanArtist,
                            artistId = byline?.array("runs").orEmpty().firstNotNullOfOrNull {
                                (it as? JsonObject)?.obj("navigationEndpoint")?.obj("browseEndpoint")
                                    ?.text("browseId")?.takeIf(InnertubeParser::isYouTubeChannelId)
                            },
                            thumbnailUrl = thumbnail?.text("url")?.takeIf { it.startsWith("https://") },
                            durationText = duration,
                            isRegularYouTube = true,
                        )
                        val badges = video["ownerBadges"]?.let { objects(it) }.orEmpty()
                            .mapNotNull { it.obj("metadataBadgeRenderer") }.toList()
                        val officialArtist = badges.any {
                            it.text("style") == "BADGE_STYLE_TYPE_VERIFIED_ARTIST" ||
                                it.obj("icon")?.text("iconType") == "OFFICIAL_ARTIST_BADGE"
                        }
                        tracks[id] = RegularYouTubeSearchHit(
                            song = song,
                            officialArtist = officialArtist,
                            verifiedChannel = badges.any { it.text("style") == "BADGE_STYLE_TYPE_VERIFIED" },
                            musicVideoType = video.text("musicVideoType")?.removePrefix("MUSIC_VIDEO_TYPE_"),
                        )
                    }
                }
                is JsonArray -> element.forEach { collect(it, depth + 1) }
                else -> Unit
            }
        }
        collect(contents, 0)
        return tracks.values.toList()
    }

    suspend fun resolve(song: Song, lowQuality: Boolean): Audio {
        if (song.isRegularYouTube) {
            lastSearchRoute?.let { TrackLog.d("Laya", "Regular YouTube route: last catalog search network=$it", about = song.videoId) }
        }
        val previous = prepared.value[song.videoId]
        if (previous != null && previous.lowQuality == lowQuality &&
            currentTimeMillis() / 1_000 < previous.reusableUntil
        ) {
            TrackLog.d("Laya", "Regular YouTube: reused prepared audio for ${previous.resolved.videoId}", about = song.videoId)
            return previous.resolved.audio
        }

        val visitor = visitorLock.withLock {
            playback.visitorData ?: playback.fetchFreshVisitorData()
        } ?: error("YouTube did not start a guest playback session")
        val resolved = resolveFresh(song, lowQuality, visitor, previous)
        rememberAudio(song.videoId, resolved, lowQuality)
        return resolved.audio
    }

    private suspend fun resolveFresh(song: Song, lowQuality: Boolean, visitor: String, previous: Prepared?): Resolved {
        // An ordinary ID already goes straight to its player. Only the previously matched ID or
        // progressive format needs a shortcut here to avoid running the discovery path again.
        val remembered = previous?.resolved
        val rememberedProgressiveId = remembered?.takeIf { it.audio.mime == "video/mp4" }?.videoId
        if (remembered != null && (remembered.videoId != song.videoId || rememberedProgressiveId != null)) {
            val id = remembered.videoId
            val audio = if (rememberedProgressiveId != null) {
                progressiveAudio(id, visitor)
            } else {
                val response = playerResponse(id, visitor)
                if (response.playability() == "OK" && response.obj("videoDetails")?.text("videoId") == id) {
                    pickAdaptiveAudio(response, lowQuality)
                } else null
            }
            if (audio != null && probeAudio(audio, song.videoId)) {
                TrackLog.d("Laya", "Regular YouTube: refreshed audio for saved video ID $id", about = song.videoId)
                return Resolved(id, audio)
            }
            TrackLog.d("Laya", "Regular YouTube: saved video ID $id could not be refreshed", about = song.videoId)
            prepared.update { entries -> if (entries[song.videoId] === previous) entries - song.videoId else entries }
        }

        // A song whose own video is blocked here was found playing under another ID once: try that first, so only the
        // first play pays for the search (the in-memory cache above is lost when the app closes).
        if (remembered == null) savedAlias(song.videoId)?.let { alias ->
            val response = playerResponse(alias, visitor)
            val audio = if (response.playability() == "OK" && response.obj("videoDetails")?.text("videoId") == alias) {
                pickAdaptiveAudio(response, lowQuality)
            } else null
            if (audio != null && probeAudio(audio, song.videoId)) {
                TrackLog.d("Laya", "Regular YouTube: playing saved replacement $alias", about = song.videoId)
                return Resolved(alias, audio)
            }
            TrackLog.d("Laya", "Regular YouTube: saved replacement $alias no longer plays", about = song.videoId)
            forgetAlias(song.videoId)
        }
        val videoId = song.videoId.takeIf(videoIdPattern::matches) ?: matchVideo(song)
            ?: throw StreamResolver.PermanentlyUnplayableException("This track has no verified match on YouTube")
        val initial = playerResponse(videoId, visitor)
        val state = initial.playability()
        if (state != "OK") TrackLog.d("Laya", "Regular YouTube: player status=${state ?: "missing"}", about = videoId)
        val response = if (state == "UNPLAYABLE") {
            try {
                val replacement = withTimeoutOrNull(4_000) { findCurrentRecording(initial, videoId, visitor, song.albumName) }
                if (replacement == null) TrackLog.d("Laya", "Regular YouTube: no verified current video", about = videoId)
                replacement ?: initial
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                TrackLog.w("Laya", "Regular YouTube: current video lookup failed (${failure::class.simpleName})", about = videoId)
                initial
            }
        } else initial
        val selectedId = if (response === initial) videoId
            else response.obj("videoDetails")?.text("videoId") ?: videoId
        val picked = if (response.playability() == "OK") {
            pickAdaptiveAudio(response, lowQuality)
                ?: throw StreamResolver.PermanentlyUnplayableException("This video has no available AAC audio stream")
        } else {
            val progressive = if (state == "UNPLAYABLE" && videoId != rememberedProgressiveId &&
                initial.recording()?.author?.endsWith(" - Topic") == true
            ) {
                withTimeoutOrNull(4_000) { progressiveAudio(videoId, visitor) }
            } else null
            progressive ?: throw StreamResolver.PermanentlyUnplayableException(
                response.obj("playabilityStatus")?.text("reason")?.take(160)
                    ?: "This video is unavailable on YouTube",
            )
        }
        if (!probeAudio(picked, song.videoId)) {
            throw StreamResolver.PermanentlyUnplayableException("YouTube did not serve a playable audio range")
        }
        if (selectedId != song.videoId) saveAlias(song.videoId, selectedId)
        return Resolved(selectedId, picked)
    }

    private fun pickAdaptiveAudio(response: JsonObject, lowQuality: Boolean): Audio? {
        val formats = response.obj("streamingData")?.array("adaptiveFormats").orEmpty()
            .mapNotNull { it as? JsonObject }
            .mapNotNull { readAudio(it, "audio/mp4", playerProfile) }
        val audio = if (lowQuality) formats.minByOrNull { it.kbps } else formats.maxByOrNull { it.kbps }
        return audio?.withChannel(response)
    }

    private suspend fun probeAudio(audio: Audio, songId: String): Boolean =
        StreamResolver.probePlaybackUrl(audio.url, songId, audio.headers, allowProgressiveMp4 = audio.mime == "video/mp4")

    private suspend fun matchVideo(song: Song): String? {
        val target = TrackMatcher.targetOf(song)
        if (target.artist.isBlank()) return null
        val query = TrackMatcher.queries(target).firstOrNull() ?: return null
        val candidates = searchHits(searchResponse(query)).map { it.song }
        val match = TrackMatcher.best(candidates, target) ?: return null
        TrackLog.d("Laya", "Regular YouTube: matched catalog track to ${match.videoId}", about = song.videoId)
        return match.videoId
    }

    private fun readAudio(format: JsonObject, mime: String, profile: YouTubeClient): Audio? {
        val declared = format.text("mimeType") ?: return null
        if (declared.substringBefore(';') != mime || "mp4a" !in declared) return null
        val raw = format.text("url") ?: return null
        val url = runCatching { Url(raw) }.getOrNull() ?: return null
        if (url.protocol != URLProtocol.HTTPS || !url.host.endsWith(".googlevideo.com")) return null
        val bitrate = if (mime == "audio/mp4") {
            format.text("averageBitrate")?.toIntOrNull() ?: format.text("bitrate")?.toIntOrNull() ?: 0
        } else 0 // The MP4's advertised bitrate includes video.
        val length = format.text("contentLength")?.toLongOrNull() ?: url.parameters["clen"]?.toLongOrNull() ?: -1L
        return Audio(raw, length, bitrate / 1_000, mime, profile)
    }

    private suspend fun progressiveAudio(videoId: String, visitor: String): Audio? {
        val profile = YouTubeClient.IOS_PRODUCER
        TrackLog.d("Laya", "Regular YouTube: trying the same video as progressive MP4", about = videoId)
        val response = playerResponse(videoId, visitor, profile)
        if (response.playability() != "OK" || response.obj("videoDetails")?.text("videoId") != videoId) return null
        return response.obj("streamingData")?.array("formats").orEmpty()
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it.text("itag") == "18" }
            ?.let { readAudio(it, "video/mp4", profile) }
            ?.withChannel(response)
    }

    private fun Audio.withChannel(response: JsonObject): Audio {
        val details = response.obj("videoDetails") ?: return this
        val id = details.text("channelId")?.takeIf(InnertubeParser::isYouTubeChannelId) ?: return this
        return copy(channelId = id, channelName = details.text("author"))
    }

    private suspend fun playerResponse(
        videoId: String, visitor: String, profile: YouTubeClient = playerProfile,
    ): JsonObject = parseResponse(playback.player(profile, videoId, requestVisitorData = visitor))

    /** A catalogued recording may have a new public video ID on the same official channel. */
    private suspend fun findCurrentRecording(
        original: JsonObject, id: String, visitor: String, albumName: String?,
    ): JsonObject? {
        val recording = original.recording()?.takeIf { it.author.endsWith(" - Topic") }
        if (recording == null) {
            TrackLog.d("Laya", "Regular YouTube: missing official recording metadata for current video lookup", about = id)
            return null
        }
        val artist = recording.author.removeSuffix(" - Topic")
        val title = normalizeNfkc(recording.title)
        val aliases = titleAliases(title)
        if (aliases.isEmpty()) return null
        val checked = mutableSetOf(id)
        // A playable upload of the same song that isn't the identical release (the official video on the artist's own
        // channel, a few seconds longer): kept as a last resort, so a song YouTube blocks in its catalogue form still
        // plays when no lossless source has it, instead of failing outright.
        var nearMatch: Pair<String, JsonObject>? = null
        suspend fun verify(candidates: Sequence<String>): JsonObject? {
            for (candidate in candidates.filter { checked.add(it) }.take(MAX_RECORDING_CANDIDATES)) {
                val latest = playerResponse(candidate, visitor)
                val details = latest.recording()
                val playable = latest.playability() == "OK" && latest.obj("videoDetails")?.text("videoId") == candidate
                if (playable && details != null && recording.isSameRelease(details, aliases)) {
                    TrackLog.d("Laya", "Regular YouTube: current public video ID $candidate", about = id)
                    return latest
                }
                if (playable && details != null && nearMatch == null && recording.isNearMatch(details, aliases, artist)) {
                    nearMatch = candidate to latest
                }
                TrackLog.d(
                    "Laya",
                    "Regular YouTube: rejected current video candidate status=${latest.playability() ?: "missing"}" +
                        (details?.let { " author=${it.author} length=${it.seconds}s (release ${recording.seconds}s)" } ?: ""),
                    about = id,
                )
            }
            return null
        }
        fun nearMatchOrNull(): JsonObject? = nearMatch?.let { (candidate, response) ->
            TrackLog.d("Laya", "Regular YouTube: no identical release; playing near match $candidate", about = id)
            response
        }
        // Use the same guest session that will play the resulting ID.
        val queries = (listOf("$title $artist") + titleParts(title).map { "$it $artist" } +
            "$title ${recording.author}").distinct().take(4)
        for (query in queries) {
            val results = parseResponse(playback.search(YouTubeClient.WEB, query = query, setLogin = false))
            val candidates = searchHits(results).map { it.song }
                .filter { it.videoId !in checked && titleAliases(it.title) == aliases }
                .sortedByDescending { it.artist.removeSuffix(" - Topic").equals(artist, ignoreCase = true) }
            TrackLog.d("Laya", "Regular YouTube: direct current video lookup, ${candidates.size} title matches", about = id)
            verify(candidates.asSequence().map { it.videoId })?.let { return it }
        }
        // Some Topic audio uploads are listed in an artist's official release card only.
        val channel = parseResponse(playback.browse(YouTubeClient.WEB, browseId = recording.channel))
        val releaseTitles = setOf(aliases) + listOfNotNull(albumName?.let(::titleAliases)?.takeIf { it.isNotEmpty() })
        val previews = channel["contents"]?.let { youtubeReleasePreviews(it, releaseTitles) } ?: return nearMatchOrNull()
        return verify(previews) ?: nearMatchOrNull()
    }

    private fun youtubeReleasePreviews(
        node: JsonElement, titles: Set<Set<String>>, depth: Int = 0,
    ): Sequence<String> = sequence {
        if (depth > 32) return@sequence
        when (node) {
            is JsonObject -> {
                val card = node.obj("lockupViewModel")
                if (card == null) {
                    for (child in node.values) yieldAll(youtubeReleasePreviews(child, titles, depth + 1))
                } else if (card.text("contentType") == "LOCKUP_CONTENT_TYPE_ALBUM") {
                    val title = card.obj("metadata")?.obj("lockupMetadataViewModel")?.obj("title")?.text("content")
                    if (title != null && titleAliases(title) in titles) {
                        val inline = card.obj("itemPlayback")?.obj("inlinePlayerData")
                        for (action in listOf("onVisible", "onSelect")) {
                            val id = inline?.obj(action)?.obj("innertubeCommand")?.obj("watchEndpoint")?.text("videoId")
                            if (id != null && videoIdPattern.matches(id)) yield(id)
                        }
                    }
                }
            }
            is JsonArray -> for (child in node) yieldAll(youtubeReleasePreviews(child, titles, depth + 1))
            else -> Unit
        }
    }

    private fun JsonObject.recording(): Recording? {
        val details = obj("videoDetails") ?: return null
        val title = details.text("title") ?: return null
        val author = details.text("author") ?: return null
        val channel = details.text("channelId") ?: return null
        val seconds = details.text("lengthSeconds")?.toIntOrNull()?.takeIf { it > 0 } ?: return null
        return Recording(title, author, channel, seconds)
    }

    private fun JsonObject.playability() = obj("playabilityStatus")?.text("status")

    private suspend fun searchResponse(query: String) = guestRequest("search", "query", query)
    private suspend fun guestBrowse(browseId: String?, continuation: String?) =
        if (continuation != null) guestRequest("browse", "continuation", continuation)
        else guestRequest("browse", "browseId", requireNotNull(browseId))

    private suspend fun guestRequest(endpoint: String, field: String, value: String): JsonObject {
        val profile = YouTubeClient.WEB
        val deviceLocale = deviceLocale()
        val body = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", profile.clientName)
                    put("clientVersion", profile.clientVersion)
                    put("hl", deviceLocale.language)
                    deviceLocale.country?.let { put("gl", it) }
                })
            })
            put(field, value)
        }
        return parseResponse(catalogHttp.post("$ORIGIN/youtubei/v1/$endpoint?prettyPrint=false") {
            contentType(ContentType.Application.Json)
            header("Origin", ORIGIN)
            header("X-YouTube-Client-Name", profile.clientId)
            header("X-YouTube-Client-Version", profile.clientVersion)
            setBody(body.toString())
        })
    }

    private suspend fun parseResponse(response: HttpResponse): JsonObject {
        if (!response.status.isSuccess()) error("YouTube request failed (HTTP ${response.status.value})")
        return Json.parseToJsonElement(response.bodyAsText()) as? JsonObject ?: error("Invalid YouTube response")
    }

    private fun JsonObject.obj(key: String) = this[key] as? JsonObject
    private fun JsonObject.array(key: String) = this[key] as? JsonArray
    private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.label(key: String): String? {
        val value = obj(key) ?: return null
        return (value.text("simpleText") ?: value.array("runs").orEmpty().joinToString("") {
            (it as? JsonObject)?.text("text").orEmpty()
        }).trim().takeIf { it.isNotEmpty() }
    }
}
