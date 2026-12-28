package com.example.network

import android.content.Context
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.example.data.prefs.DohProviderOption
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.IOException
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Applies the DNS-over-HTTPS provider chosen in Settings to WebView traffic (through
 * [LoopbackProxy]) and to OkHttp clients that use this object as their [Dns].
 *
 * If the DoH server cannot be reached, the system resolver is used so browsing keeps working
 * (for example on captive-portal Wi-Fi).
 */
object SecureDns : Dns {

    private const val TAG = "BeeSurfDns"
    private const val CACHE_MS = 60_000L

    @Volatile
    private var resolver: Dns? = null
    private val cache = ConcurrentHashMap<String, Pair<Long, List<InetAddress>>>()
    private val proxy = LoopbackProxy(::lookup)
    private val bootstrapClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    override fun lookup(hostname: String): List<InetAddress> {
        val doh = resolver
        // IP literals and local network names cannot be answered by a public DoH server.
        if (doh == null || isLocalOrLiteral(hostname)) return Dns.SYSTEM.lookup(hostname)
        val now = System.currentTimeMillis()
        cache[hostname]?.let { (expires, addresses) -> if (expires > now) return addresses }
        val addresses = try {
            doh.lookup(hostname)
        } catch (e: UnknownHostException) {
            // Fall back only when the DoH server could not be reached. A "no such host" or a
            // blocked-domain answer (Quad9) must be respected.
            val cause = e.cause
            if (cause is IOException && cause !is UnknownHostException) return Dns.SYSTEM.lookup(hostname)
            throw e
        }
        if (cache.size > 500) cache.clear()
        cache[hostname] = (now + CACHE_MS) to addresses
        return addresses
    }

    private fun isLocalOrLiteral(host: String): Boolean =
        !host.contains('.') || host.contains(':') ||
            host.all { it.isDigit() || it == '.' } ||
            host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa")

    /** Call on the main thread whenever the setting changes. */
    fun apply(context: Context, providerId: String) {
        val provider = DohProviderOption.fromId(providerId)
        cache.clear()
        resolver = build(provider)
        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                Log.w(TAG, "This WebView cannot override the proxy; web pages use system DNS")
                return
            }
            val executor = ContextCompat.getMainExecutor(context)
            if (resolver == null) {
                ProxyController.getInstance().clearProxyOverride(executor) {}
            } else {
                val config = ProxyConfig.Builder()
                    .addProxyRule("http://127.0.0.1:${proxy.start()}")
                    .build()
                ProxyController.getInstance().setProxyOverride(config, executor) {}
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not apply DNS setting: ${e.message}")
        }
    }

    private fun build(provider: DohProviderOption): Dns? {
        val bootstrap = when (provider) {
            DohProviderOption.CLOUDFLARE -> listOf("1.1.1.1", "1.0.0.1")
            DohProviderOption.QUAD9 -> listOf("9.9.9.9", "149.112.112.112")
            DohProviderOption.GOOGLE -> listOf("8.8.8.8", "8.8.4.4")
            DohProviderOption.SYSTEM -> return null
        }
        return DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(provider.endpoint.toHttpUrl())
            .bootstrapDnsHosts(bootstrap.map { InetAddress.getByName(it) })
            .build()
    }
}
