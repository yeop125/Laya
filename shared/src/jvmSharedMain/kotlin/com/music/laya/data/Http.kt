package com.music.laya.data

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * One OkHttp client for the whole app.
 *
 * This matters: googlevideo binds a stream URL to the connection context of
 * the `player` request that minted it. If Innertube and ExoPlayer used
 * separate HTTP stacks they could resolve to different addresses (v4 vs v6)
 * and the media fetch would come back 403. Sharing the client keeps DNS,
 * address family and connection pooling identical for both.
 *
 * That sharing has a cost the defaults don't budget for. Every request the
 * app makes — [Innertube]'s player/browse calls, NewPipe's own signature and
 * `next`-endpoint fetches, [ChunkedDataSource][com.music.laya.playback.ChunkedDataSource]
 * and [AudioCache][com.music.laya.playback.AudioCache]'s multi-megabyte
 * chunk downloads, and every [StreamResolver] probe — funnels through this
 * one client, and OkHttp's stock [Dispatcher] allows only 5 requests in
 * flight to a single host at a time. A track streaming while its successor
 * pre-caches is two or three of those requests already; a resolve running
 * alongside them queues behind whichever is occupying the rest — invisibly,
 * since a request stuck in OkHttp's queue and a slow server both just look
 * like a request that took several extra seconds. Sized well past anything
 * this app actually drives concurrently, so the queue is never the reason a
 * request was slow.
 */
object Http {

    // ---- Temporary data-usage instrumentation --------------------------
    //
    // Added to answer, with real numbers instead of code-reading, which of
    // this app's network callers actually account for the reported data
    // usage (issue #48): every request funnels through this one client, so
    // a network interceptor here sees every byte the app receives,
    // regardless of which subsystem asked for it. Categorised by host —
    // googlevideo.com is YouTube's own audio bytes (and StreamResolver's
    // probes, distinguishable by their small actual read against a 2MB
    // Range ask), a canvas provider's CDN is motion artwork, youtube.com /
    // youtubei is API/extraction traffic. Grep logcat for "BCDataUsage"
    // during a play session; each line is one response with its actual
    // transferred bytes and the running total for its host.
    //
    // Left in place rather than deleted — the investigation this served is
    // not the last one this app will need — but off by default: flip to
    // true only while actively measuring. Wrapping every response body in a
    // counting source and writing a log line per request is not free, and
    // paying that on every install for a question already answered is the
    // wrong trade.
    private const val USAGE_LOGGING_ENABLED = false
    private const val USAGE_TAG = "BCDataUsage"
    private val usageTotals = ConcurrentHashMap<String, AtomicLong>()

    private class CountingSource(source: Source, private val onClose: (Long) -> Unit) :
        ForwardingSource(source) {
        private var bytes = 0L
        override fun read(sink: Buffer, byteCount: Long): Long {
            val read = super.read(sink, byteCount)
            if (read > 0) bytes += read
            return read
        }
        override fun close() {
            super.close()
            onClose(bytes)
        }
    }

    private class CountedBody(
        private val delegate: ResponseBody,
        private val counted: BufferedSource,
    ) : ResponseBody() {
        override fun contentType() = delegate.contentType()
        override fun contentLength() = delegate.contentLength()
        override fun source() = counted
    }

    private val usageInterceptor = okhttp3.Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        val body = response.body
        val host = request.url.host
        val range = request.header("Range")
        val counting = CountingSource(body.source()) { bytes ->
            val total = usageTotals.computeIfAbsent(host) { AtomicLong() }.addAndGet(bytes)
            DebugLog.d(
                USAGE_TAG,
                "$host ${request.method} ${request.url.encodedPath} " +
                    "range=$range status=${response.code} bytes=$bytes total[$host]=$total",
            )
        }.buffer()
        response.newBuilder().body(CountedBody(body, counting)).build()
    }
    // ---- End temporary instrumentation ----------------------------------

    /**
     * Adds the WebDAV Basic credential to requests aimed at the configured
     * server, so both PROPFIND listings and ExoPlayer's media fetches (which
     * share this client via OkHttpDataSource) authenticate the same way.
     *
     * Read off [com.music.laya.data.webdav.WebDavAuth] rather than prefs
     * so the network layer never touches storage: AppSettings publishes here.
     */
    private val webDavInterceptor = okhttp3.Interceptor { chain ->
        val request = chain.request()
        if (request.header("Authorization") == null &&
            com.music.laya.data.webdav.WebDavAuth.shouldAuthorize(request.url.scheme, request.url.host, request.url.port)
        ) {
            val header = com.music.laya.data.webdav.WebDavAuth.authHeader
            if (!header.isNullOrBlank()) {
                return@Interceptor chain.proceed(
                    request.newBuilder().header("Authorization", header).build(),
                )
            }
        }
        chain.proceed(request)
    }

    /** Frozen at process startup: API, Media3 playback and downloads share the route. */
    @Volatile private var startupRoute: AppProxyRoute = AppProxyRoute.DIRECT
    @Volatile private var preparedClient: OkHttpClient? = null
    @Volatile private var preparedCatalogClient: OkHttpClient? = null
    @Volatile var proxyScope: AppProxyScope = AppProxyScope.ALL
        private set
    @Volatile private var startupProxyAuthorization: String? = null

    val configuredRoute: AppProxyRoute
        get() = startupRoute

    @Synchronized
    fun configureAtStartup(route: AppProxyRoute, proxyAuthorization: String? = null, scope: AppProxyScope = AppProxyScope.ALL) {
        check(preparedClient == null && preparedCatalogClient == null) { "Proxy changes require restarting Laya" }
        val validated = route.validated()
        require(validated.kind != AppProxyKind.WIREGUARD_LOCAL || !proxyAuthorization.isNullOrBlank()) {
            "An authenticated local WireGuard proxy requires a startup credential"
        }
        startupRoute = validated
        proxyScope = scope
        startupProxyAuthorization = proxyAuthorization
        if (validated.kind == AppProxyKind.SOCKS5 && validated.hasCredentials) answerSocksLogin(validated)
    }

    /**
     * SOCKS5 user/password login (RFC 1929): the platform's SOCKS socket asks java.net.Authenticator for it, naming
     * the proxy host and "SOCKS5". Answered for exactly that host and protocol, so no other challenge (a website's,
     * another proxy's) is ever given these credentials.
     */
    private fun answerSocksLogin(route: AppProxyRoute) {
        java.net.Authenticator.setDefault(socksLogin(route))
    }

    internal fun socksLogin(route: AppProxyRoute): java.net.Authenticator =
        object : java.net.Authenticator() {
            override fun getPasswordAuthentication(): java.net.PasswordAuthentication? {
                val protocol = requestingProtocol ?: return null
                if (!protocol.equals("SOCKS5", ignoreCase = true)) return null
                if (!requestingHost.orEmpty().equals(route.host, ignoreCase = true)) return null
                if (requestingPort != route.port) return null
                return java.net.PasswordAuthentication(route.username, route.password.toCharArray())
            }
        }

    val client: OkHttpClient
        get() = preparedClient ?: synchronized(this) {
            preparedClient ?: clientFor(startupRoute, proxyScope, catalog = false).also { preparedClient = it }
        }

    /** Lists and search may use the proxy while media URL resolution and bytes stay direct. */
    val catalogClient: OkHttpClient
        get() = preparedCatalogClient ?: synchronized(this) {
            preparedCatalogClient ?: clientFor(startupRoute, proxyScope, catalog = true)
                .also { preparedCatalogClient = it }
        }

    internal fun clientFor(route: AppProxyRoute, scope: AppProxyScope, catalog: Boolean): OkHttpClient =
        newClient(if (scope == AppProxyScope.ALL || scope == AppProxyScope.LISTS_ONLY && catalog) route else AppProxyRoute.DIRECT)

    internal fun newClient(route: AppProxyRoute): OkHttpClient = OkHttpClient.Builder()
        .apply {
            if (route.kind != AppProxyKind.DIRECT) proxy(route.javaProxy())
            if (route.kind == AppProxyKind.HTTPS) socketFactory(TlsProxySocketFactory(route.host))
            // WireGuard's loopback listener requires per-process Basic auth.
            // OkHttp answers *proxy* 407 challenges, never sends the credential
            // as an Authorization header to Google/YouTube origins.
            // An HTTP(S) proxy that asks for a login (407): Basic, answered once per request so a wrong
            // password fails rather than loops.
            if ((route.kind == AppProxyKind.HTTP || route.kind == AppProxyKind.HTTPS) && route.hasCredentials) {
                val secret = okhttp3.Credentials.basic(route.username, route.password)
                proxyAuthenticator(okhttp3.Authenticator { _, response ->
                    if (response.request.header("Proxy-Authorization") == secret) null
                    else response.request.newBuilder().header("Proxy-Authorization", secret).build()
                })
            }
            if (route.kind == AppProxyKind.WIREGUARD_LOCAL) {
                proxyAuthenticator(okhttp3.Authenticator { _, response ->
                    val secret = startupProxyAuthorization ?: return@Authenticator null
                    if (response.request.header("Proxy-Authorization") == secret) {
                        null
                    } else {
                        response.request.newBuilder()
                            .header("Proxy-Authorization", secret)
                            .build()
                    }
                })
            }
        }
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .dispatcher(Dispatcher().apply { maxRequestsPerHost = 16 })
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .addInterceptor(webDavInterceptor)
        .apply { if (USAGE_LOGGING_ENABLED) addNetworkInterceptor(usageInterceptor) }
        .build()
}
