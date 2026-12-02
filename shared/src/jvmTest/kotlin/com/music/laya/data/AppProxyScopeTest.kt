package com.music.laya.data

import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.util.concurrent.TimeUnit
import kotlin.test.*

class AppProxyScopeTest {
    @Test fun listsOnlyProxiesCatalogRequestsAndKeepsAudioDirect() = verify(AppProxyScope.LISTS_ONLY, true, false)
    @Test fun everythingProxiesCatalogAndAudio() = verify(AppProxyScope.ALL, true, true)
    @Test fun offKeepsBothDirectEvenWithASavedProxy() = verify(AppProxyScope.OFF, false, false)

    private fun verify(scope: AppProxyScope, catalogProxied: Boolean, audioProxied: Boolean) {
        MockWebServer().use { origin -> MockWebServer().use { proxy ->
            origin.start(); proxy.start()
            origin.enqueue(MockResponse().setBody("origin")); origin.enqueue(MockResponse().setBody("origin"))
            proxy.enqueue(MockResponse().setBody("proxy")); proxy.enqueue(MockResponse().setBody("proxy"))
            val route = AppProxyRoute(AppProxyKind.HTTP, "127.0.0.1", proxy.port)
            for ((catalog, proxied) in listOf(true to catalogProxied, false to audioProxied)) {
                val client = Http.clientFor(route, scope, catalog).newBuilder().callTimeout(3, TimeUnit.SECONDS).build()
                try {
                    client.newCall(Request.Builder().url(origin.url(if (catalog) "/youtubei/v1/browse" else "/videoplayback")).build())
                        .execute().use { response -> assertEquals(if (proxied) "proxy" else "origin", response.body.string()) }
                } finally { client.connectionPool.evictAll(); client.dispatcher.executorService.shutdown() }
            }
            assertEquals(listOf(catalogProxied, audioProxied).count { it }, proxy.requestCount)
            assertEquals(listOf(catalogProxied, audioProxied).count { !it }, origin.requestCount)
        } }
    }
}
