package com.music.laya.playback.cast

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Hands a Cast receiver a stream through this phone (#28).
 *
 * With the in-app proxy on, every stream URL the phone resolves was asked for from the proxy's address, and
 * YouTube's are tied to the address that asked (`ip=` in the URL): a receiver on the home network fetching it
 * directly is refused, and the track is "can't cast". So the receiver is given `http://<phone>:<port>/c/<token>`
 * instead, and the phone fetches the stream through the same proxied client it plays with, passing the receiver's
 * Range on so seeking works.
 *
 * Only a token the phone handed out is served, only to an address on the local network, and only the last
 * [MAX_TARGETS] of them. Started on the first cast that needs it and left listening for the process.
 */
class CastRelay(
    private val client: () -> OkHttpClient,
    /** Tests relay to themselves; the phone serves only the local network. */
    private val allowLoopback: Boolean = false,
) {
    private val targets = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > MAX_TARGETS
    }
    private val random = SecureRandom()
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "laya-cast-relay").apply { isDaemon = true } }
    @Volatile private var server: ServerSocket? = null

    /** The relay's address for [url], as [host] (this phone on the receiver's network) is reached; null if it can't listen. */
    fun urlFor(url: String, host: String): String? {
        val port = listen() ?: return null
        val token = synchronized(targets) {
            targets.entries.firstOrNull { it.value == url }?.key
                ?: ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }.also { targets[it] = url }
        }
        return "http://$host:$port/c/$token"
    }

    @Synchronized
    private fun listen(): Int? {
        server?.takeIf { !it.isClosed }?.let { return it.localPort }
        val socket = try { ServerSocket(0, 16) } catch (_: IOException) { return null }
        server = socket
        Thread({
            while (!socket.isClosed) {
                val connection = try { socket.accept() } catch (_: IOException) { break }
                pool.execute { runCatching { serve(connection) } }
            }
        }, "laya-cast-relay-accept").apply { isDaemon = true }.start()
        return socket.localPort
    }

    private fun serve(connection: Socket) = connection.use { socket ->
        socket.soTimeout = 30_000
        val out = socket.getOutputStream()
        val remote = socket.inetAddress
        if (!(remote.isSiteLocalAddress || remote.isLinkLocalAddress || (allowLoopback && remote.isLoopbackAddress))) {
            return@use respond(out, 403, "Forbidden")
        }
        val input = BufferedInputStream(socket.getInputStream())
        val request = readLine(input)?.split(' ') ?: return@use
        if (request.size < 2) return@use respond(out, 400, "Bad Request")
        val method = request[0]
        var range: String? = null
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0 && line.substring(0, colon).trim().equals("Range", ignoreCase = true)) {
                range = line.substring(colon + 1).trim()
            }
        }
        if (method != "GET" && method != "HEAD") return@use respond(out, 405, "Method Not Allowed")
        val token = request[1].substringBefore('?').removePrefix("/c/")
        val url = synchronized(targets) { targets[token] } ?: return@use respond(out, 404, "Not Found")
        val upstream = Request.Builder().url(url).method(method, null).apply { range?.let { header("Range", it) } }.build()
        client().newCall(upstream).execute().use { response ->
            val head = StringBuilder("HTTP/1.1 ${response.code} ${response.message.ifBlank { "OK" }}\r\n")
            for (name in PASSED_HEADERS) response.header(name)?.let { head.append("$name: $it\r\n") }
            if (response.header("Accept-Ranges") == null) head.append("Accept-Ranges: bytes\r\n")
            head.append("Access-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n")
            out.write(head.toString().toByteArray(Charsets.ISO_8859_1))
            if (method == "GET") response.body.byteStream().copyTo(out, 64 * 1024)
            out.flush()
        }
    }

    private fun respond(out: OutputStream, code: Int, reason: String) {
        out.write("HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }

    /** One CRLF-ended header line, or null at the end of the stream; capped so a client cannot make it grow. */
    private fun readLine(input: InputStream): String? {
        val line = StringBuilder()
        while (true) {
            val c = input.read()
            if (c == -1) return if (line.isEmpty()) null else line.toString()
            if (c == '\n'.code) return line.toString().trimEnd('\r')
            if (line.length >= 8192) throw IOException("header line too long")
            line.append(c.toChar())
        }
    }

    companion object {
        private const val MAX_TARGETS = 64
        private val PASSED_HEADERS = listOf("Content-Type", "Content-Length", "Content-Range", "Accept-Ranges")

        /** This phone's IPv4 address on the local network (Wi-Fi first), as a receiver there reaches it. */
        fun lanAddress(): String? {
            val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList().orEmpty() }.getOrDefault(emptyList())
            return interfaces
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
                ?.hostAddress
        }
    }
}
