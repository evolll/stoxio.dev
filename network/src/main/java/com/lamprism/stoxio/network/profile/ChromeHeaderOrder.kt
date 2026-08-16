package com.lamprism.stoxio.network.profile

import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component

/**
 * Reorders outbound headers into a stable Chrome-like header sequence.
 *
 * Known browser headers are emitted in the canonical order first; unknown or request-specific headers
 * follow in their original order. Matching is case-insensitive and every value is preserved.
 *
 * @author RollW
 */
@Component
class ChromeHeaderOrder {

    fun order(headers: HttpHeaders): HttpHeaders {
        val ordered = HttpHeaders()
        val seen = HashSet<String>()
        for (canonicalName in CANONICAL_HEADER_ORDER) {
            for (name in headers.headerNames()) {
                val values = headers.get(name) ?: continue
                if (name.equals(canonicalName, ignoreCase = true) && seen.add(name.lowercase())) {
                    ordered.addAll(name, values)
                }
            }
        }
        for (name in headers.headerNames()) {
            val values = headers.get(name) ?: continue
            if (seen.add(name.lowercase())) {
                ordered.addAll(name, values)
            }
        }
        return ordered
    }

    companion object {
        private val CANONICAL_HEADER_ORDER = listOf(
            "Host",
            "User-Agent",
            "Accept",
            "Accept-Language",
            "Accept-Encoding",
            "Sec-CH-UA",
            "Sec-CH-UA-Mobile",
            "Sec-CH-UA-Platform",
            "Sec-CH-UA-Platform-Version",
            "Sec-CH-UA-Arch",
            "Sec-CH-UA-Bitness",
            "Upgrade-Insecure-Requests",
            "Cache-Control",
            "Pragma",
            "Sec-Fetch-Site",
            "Sec-Fetch-Mode",
            "Sec-Fetch-User",
            "Sec-Fetch-Dest",
            "Referer",
            "Origin",
            "X-Requested-With",
            "Content-Type",
            "Content-Length",
            "DNT",
            "Connection",
        )
    }
}
