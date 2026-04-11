package com.mts.syncservice

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress

/**
 * DNS-over-HTTPS resolver using Cloudflare DoH service.
 * Used for the app's own bootstrap resolution needs (e.g., resolving the VPN server hostname).
 *
 * This ensures DNS queries don't appear as standard DNS on port 53,
 * avoiding the "192.168.x.x DNS" detection pattern.
 */
object DohResolver {

    private val client = OkHttpClient.Builder().build()
    private const val DOH_URL = "https://cloudflare-dns.com/dns-query"

    /**
     * Resolve a hostname to a list of InetAddress using DoH.
     * Returns empty list if resolution fails.
     */
    fun resolve(hostname: String): List<InetAddress> {
        return try {
            val url = DOH_URL.toHttpUrl().newBuilder()
                .addQueryParameter("name", hostname)
                .addQueryParameter("type", "A")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()

                val body = response.body?.string() ?: return emptyList()

                // Parse JSON response for "Answer" array with "data" fields
                // Format: { "Answer": [ { "type": 1, "data": "1.2.3.4" }, ... ] }
                Regex(""""data"\s*:\s*"([\d.]+)"""")
                    .findAll(body)
                    .mapNotNull { match ->
                        try {
                            InetAddress.getByName(match.groupValues[1])
                        } catch (e: Exception) {
                            null
                        }
                    }
                    .toList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
