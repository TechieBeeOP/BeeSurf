package com.example.network

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

/**
 * Minimal HTTP proxy bound to 127.0.0.1. WebView has no DNS API, so it is pointed at this proxy,
 * and the proxy resolves host names with [resolve]. HTTPS stays end-to-end encrypted: the proxy
 * only relays the bytes of a CONNECT tunnel.
 */
class LoopbackProxy(private val resolve: (String) -> List<InetAddress>) {

    private val pool = Executors.newCachedThreadPool { task ->
        Thread(task, "beesurf-proxy").apply { isDaemon = true }
    }
    private var server: ServerSocket? = null

    /** Starts the proxy if needed and returns its port. */
    @Synchronized
    fun start(): Int {
        server?.let { return it.localPort }
        val socket = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"))
        server = socket
        pool.execute {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    pool.execute { handle(client) }
                } catch (_: IOException) {
                    // Socket closed or a single accept failed; the loop condition decides.
                }
            }
        }
        return socket.localPort
    }

    private fun handle(client: Socket) {
        var upstream: Socket? = null
        try {
            client.tcpNoDelay = true
            val input = client.getInputStream()
            val head = readHead(input) ?: return
            val lines = head.split("\r\n")
            val request = lines.first().split(" ")
            if (request.size != 3) return
            val (method, target, version) = request
            val output = client.getOutputStream()

            val isTunnel = method.equals("CONNECT", ignoreCase = true)
            // Only the authority is parsed: paths may contain characters that java.net.URI rejects.
            val authority = if (isTunnel) {
                target
            } else {
                if (!target.startsWith("http://", ignoreCase = true)) return
                target.substring(7).substringBefore('/').substringBefore('?').substringAfterLast('@')
            }
            val defaultPort = if (isTunnel) 443 else 80
            val host: String
            val port: Int
            if (authority.startsWith("[")) {
                host = authority.substring(1).substringBefore(']')
                port = authority.substringAfter("]:", "").toIntOrNull() ?: defaultPort
            } else {
                host = authority.substringBefore(':')
                port = authority.substringAfter(':', "").toIntOrNull() ?: defaultPort
            }
            if (host.isEmpty()) return

            upstream = connect(host, port)
            if (upstream == null) {
                output.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                output.flush()
                return
            }
            val remote = upstream

            if (isTunnel) {
                output.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                output.flush()
            } else {
                // Plain HTTP: send an origin-form request and allow one request per connection,
                // so a reused connection can never reach the wrong host.
                val pathStart = target.indexOf('/', target.indexOf("//") + 2)
                val path = if (pathStart >= 0) target.substring(pathStart) else "/"
                val upgrade = lines.any { it.startsWith("Upgrade:", ignoreCase = true) }
                val forwarded = StringBuilder("$method $path $version\r\n")
                lines.drop(1).filter { it.isNotEmpty() }.forEach { header ->
                    val name = header.substringBefore(':').trim().lowercase()
                    val drop = name == "proxy-connection" || (name == "connection" && !upgrade)
                    if (!drop) forwarded.append(header).append("\r\n")
                }
                if (!upgrade) forwarded.append("Connection: close\r\n")
                forwarded.append("\r\n")
                remote.getOutputStream().write(forwarded.toString().toByteArray(Charsets.ISO_8859_1))
                remote.getOutputStream().flush()
            }

            // Take both streams here: if the other direction already closed the socket, an
            // exception on the second thread would be uncaught and would crash the app.
            val toRemote = remote.getOutputStream()
            val fromRemote = remote.getInputStream()
            pool.execute {
                pipe(input, toRemote)
                runCatching { remote.shutdownOutput() }
            }
            pipe(fromRemote, output)
        } catch (_: Exception) {
            // A broken connection only affects this one request.
        } finally {
            runCatching { upstream?.close() }
            runCatching { client.close() }
        }
    }

    private fun connect(host: String, port: Int): Socket? {
        val addresses = runCatching { resolve(host) }.getOrDefault(emptyList())
        // IPv4 first: many mobile networks advertise IPv6 that does not route.
        for (address in addresses.sortedBy { if (it.address.size == 4) 0 else 1 }) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(address, port), 10_000)
                socket.tcpNoDelay = true
                return socket
            } catch (_: IOException) {
                runCatching { socket.close() }
            }
        }
        return null
    }

    /** Reads the request line and headers, up to the blank line, without consuming the body. */
    private fun readHead(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        var matched = 0
        while (buffer.size() < 64 * 1024) {
            val byte = input.read()
            if (byte == -1) return null
            buffer.write(byte)
            matched = when {
                byte == '\r'.code && (matched == 0 || matched == 2) -> matched + 1
                byte == '\n'.code && (matched == 1 || matched == 3) -> matched + 1
                byte == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) return buffer.toString("ISO-8859-1").removeSuffix("\r\n\r\n")
        }
        return null
    }

    private fun pipe(from: InputStream, to: OutputStream) {
        val chunk = ByteArray(16 * 1024)
        try {
            while (true) {
                val read = from.read(chunk)
                if (read == -1) break
                to.write(chunk, 0, read)
                to.flush()
            }
        } catch (_: IOException) {
            // The other side closed the connection.
        }
    }
}
