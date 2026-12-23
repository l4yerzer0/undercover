package com.undercover.vpn.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Measures round-trip latency over whatever path the app itself currently takes.
 *
 * This app sits inside the tunnel like any other, so the number covers
 * app → tun → sing-box → outbound → target. That is what a user reads as "ping",
 * but it is not the same as sing-box's own URLTest: URLTest talks to an outbound
 * directly and needs the target to be an outbound group, which a plain single
 * proxy is not. Once profiles gain a selector group for multiple connections,
 * switching to URLTest gives a per-connection figure instead of one for the
 * whole path.
 */
object LatencyProbe {
    private const val TAG = "LatencyProbe"
    private const val PROBE_URL = "https://cp.cloudflare.com/generate_204"
    private const val TIMEOUT_MS = 8_000

    @Volatile
    private var lastError: String? = null

    /** Round trip in milliseconds, or null if the probe failed. */
    suspend fun measure(): Long? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        val viaXray = com.undercover.vpn.bg.XrayManager.isRunning
        try {
            val startedAt = System.nanoTime()
            val url = URL(PROBE_URL)
            val rawConn = if (viaXray) {
                com.undercover.vpn.bg.XrayManager.ensureAuthenticator()
                val proxy = java.net.Proxy(
                    java.net.Proxy.Type.SOCKS,
                    java.net.InetSocketAddress(
                        com.undercover.vpn.shared.parser.XrayConfigGenerator.LOCAL_SOCKS_HOST,
                        com.undercover.vpn.bg.XrayManager.currentPort,
                    ),
                )
                url.openConnection(proxy)
            } else {
                url.openConnection()
            }
            connection = (rawConn as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Connection", "close")
                useCaches = false
            }
            connection.responseCode
            lastError = null
            (System.nanoTime() - startedAt) / 1_000_000
        } catch (e: Exception) {
            val err = "viaXray=$viaXray: ${e.javaClass.simpleName}: ${e.message}"
            if (err != lastError) {
                lastError = err
                AppLogBuffer.w(TAG, "probe failed ($err)")
            }
            null
        } finally {
            connection?.disconnect()
        }
    }
}
