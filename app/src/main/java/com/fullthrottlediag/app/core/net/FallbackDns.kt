package com.fullthrottlediag.app.core.net

import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * DNS resolver that falls back to Cloudflare DoH (1.1.1.1) when system DNS fails.
 *
 * Cloudflare's anycast IP (1.1.1.1) is reachable even when the Android emulator's
 * virtual router (10.0.2.3) can't forward DNS — the DoH request goes directly to
 * 1.1.1.1:443 by IP, so no DNS resolution is needed for the fallback itself.
 *
 * Hostname verification is intentionally disabled on the DoH-only client because
 * the TLS certificate is issued to cloudflare-dns.com, not to 1.1.1.1.
 */
object FallbackDns : Dns {

    private val dohClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .hostnameVerifier { _, _ -> true }
            .build()
    }

    override fun lookup(hostname: String): List<InetAddress> {
        return try {
            val addresses = Dns.SYSTEM.lookup(hostname)
            if (addresses.isEmpty()) throw UnknownHostException(hostname)
            addresses
        } catch (e: UnknownHostException) {
            Timber.tag("FallbackDns").w("System DNS failed for $hostname — trying Cloudflare DoH")
            dohLookup(hostname).ifEmpty { throw e }
        }
    }

    private fun dohLookup(hostname: String): List<InetAddress> {
        return try {
            val req = Request.Builder()
                .url("https://1.1.1.1/dns-query?name=$hostname&type=A")
                .header("Host", "cloudflare-dns.com")
                .header("Accept", "application/dns-json")
                .build()

            val body = dohClient.newCall(req).execute().use { it.body?.string() } ?: return emptyList()
            val answers = JSONObject(body).optJSONArray("Answer") ?: return emptyList()

            (0 until answers.length())
                .map { answers.getJSONObject(it) }
                .filter { it.getInt("type") == 1 } // A record
                .mapNotNull { obj ->
                    try { InetAddress.getByName(obj.getString("data")) } catch (_: Exception) { null }
                }
                .also { if (it.isNotEmpty()) Timber.tag("FallbackDns").i("DoH: $hostname → ${it.joinToString()}") }
        } catch (e: Exception) {
            Timber.tag("FallbackDns").e(e, "DoH lookup failed for $hostname")
            emptyList()
        }
    }
}
