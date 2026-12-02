package com.music.laya.platform

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.KtorNSURLSessionDelegate
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UnsafeNumber
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSNumber
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionAuthChallengeDisposition
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSURLSessionTaskMetrics
import platform.Foundation.NSURLSessionTaskMetricsResourceFetchType.NSURLSessionTaskMetricsResourceFetchTypeLocalCache
import platform.Foundation.NSURLSessionTaskMetricsResourceFetchType.NSURLSessionTaskMetricsResourceFetchTypeNetworkLoad
import platform.Foundation.NSURLSessionTaskTransactionMetrics
import platform.darwin.NSObject
import platform.objc.OBJC_ASSOCIATION_RETAIN_NONATOMIC
import platform.objc.objc_setAssociatedObject
import platform.objc.sel_registerName

actual fun ktorClient(config: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(Darwin) { config() }

/**
 * Marks the session configuration the way YTMUWGMarkCatalogConfiguration does
 * (an associated object keyed by the `layaCatalogRoute` selector), which the
 * proxy reads when the session is created.
 */
actual fun catalogKtorClient(config: HttpClientConfig<*>.() -> Unit): HttpClient = HttpClient(Darwin) {
    engine { configureSession { markCatalogRoute() } }
    config()
}

@OptIn(ExperimentalForeignApi::class)
private fun NSURLSessionConfiguration.markCatalogRoute() {
    objc_setAssociatedObject(
        this,
        sel_registerName("layaCatalogRoute"),
        NSNumber(bool = true),
        OBJC_ASSOCIATION_RETAIN_NONATOMIC,
    )
}

/** Collects actual URLSession metrics for these clients' HTTP requests. */
@OptIn(ExperimentalForeignApi::class, UnsafeNumber::class)
fun observedIosHttpClient(
    catalog: Boolean,
    onRoute: (path: String, route: String) -> Unit,
    config: HttpClientConfig<*>.() -> Unit,
): HttpClient {
    val configuration = NSURLSessionConfiguration.defaultSessionConfiguration().apply {
        setHTTPCookieStorage(null)
        if (catalog) markCatalogRoute()
    }
    val ktorDelegate = KtorNSURLSessionDelegate()
    val delegate = object : NSObject(), NSURLSessionDataDelegateProtocol {
        override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveData: NSData) =
            ktorDelegate.URLSession(session, dataTask, didReceiveData)

        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) =
            ktorDelegate.URLSession(session, task, didCompleteWithError)

        override fun URLSession(
            session: NSURLSession, task: NSURLSessionTask, willPerformHTTPRedirection: NSHTTPURLResponse,
            newRequest: NSURLRequest, completionHandler: (NSURLRequest?) -> Unit,
        ) = ktorDelegate.URLSession(session, task, willPerformHTTPRedirection, newRequest, completionHandler)

        override fun URLSession(
            session: NSURLSession, task: NSURLSessionTask, didReceiveChallenge: NSURLAuthenticationChallenge,
            completionHandler: (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit,
        ) = ktorDelegate.URLSession(session, task, didReceiveChallenge, completionHandler)

        override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didFinishCollectingMetrics: NSURLSessionTaskMetrics) {
            val path = task.originalRequest?.URL?.path ?: return
            val transactions = didFinishCollectingMetrics.transactionMetrics.filterIsInstance<NSURLSessionTaskTransactionMetrics>()
            val connections = transactions.filter {
                it.resourceFetchType == NSURLSessionTaskMetricsResourceFetchTypeNetworkLoad && it.response != null
            }
            val route = when {
                connections.isEmpty() -> if (transactions.any {
                    it.resourceFetchType == NSURLSessionTaskMetricsResourceFetchTypeLocalCache
                }) "cache" else "unobserved"
                connections.all { it.proxyConnection } -> "proxy"
                connections.none { it.proxyConnection } -> "direct"
                else -> "mixed"
            }
            onRoute(path, route)
        }
    }
    val session = NSURLSession.sessionWithConfiguration(configuration, delegate, delegateQueue = null)
    return HttpClient(Darwin) {
        engine { usePreconfiguredSession(session, ktorDelegate) }
        config()
    }
}
