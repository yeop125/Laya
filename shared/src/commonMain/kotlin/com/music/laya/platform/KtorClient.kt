package com.music.laya.platform

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/** A Ktor client on the platform's engine: the app's shared OkHttp on JVM (googlevideo binds URLs to it), Darwin on iOS. */
expect fun ktorClient(config: HttpClientConfig<*>.() -> Unit): HttpClient

/**
 * [ktorClient] for YouTube Music's list requests (home, library, playlists,
 * search). On iOS the in-app proxy's "lists only" mode sends these through the
 * proxy and leaves playback-address requests and audio direct.
 */
expect fun catalogKtorClient(config: HttpClientConfig<*>.() -> Unit): HttpClient
