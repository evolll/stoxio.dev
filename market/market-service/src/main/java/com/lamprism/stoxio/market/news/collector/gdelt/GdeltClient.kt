package com.lamprism.stoxio.market.news.collector.gdelt

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import org.springframework.stereotype.Service

/**
 * REST client for the GDELT DOC 2.0 article-search API (api.gdeltproject.org).
 *
 * GDELT indexes global news in 65+ languages with no API key. The DOC endpoint in ArtList mode
 * returns matching articles as JSON. GDELT rate-limits aggressively (HTTP 429 with "limit requests
 * to one every 5 seconds"), so a per-client throttle keeps the cadence under that ceiling.
 *
 * Search queries are scoped to English and Chinese via `sourcelang` filters. The shared news
 * pipeline handles article body extraction after final item selection.
 *
 * @author RollW
 */
@Service
class GdeltClient(
    private val httpClient: ExternalHttpClient,
    private val requestBudget: SourceRequestBudget,
) {

    // GDELT explicitly asks for no more than one request every 5 seconds per IP; the throttle plus
    // jitter keeps every query well under that ceiling.
    private val rateLimiter = SourceRateLimiter.ofInterval(SEARCH_INTERVAL_MS, SEARCH_JITTER_MS)

    /**
     * Searches GDELT for [query] over the recent window, filtered to English + Chinese, returning
     * the raw JSON body, or null when the request fails.
     */
    fun searchArticles(query: String, context: SourceRequestContext? = null): String? {
        if (!requestBudget.tryAcquire(BUDGET_KEY, Duration.ofMinutes(1), MINUTE_LIMIT)) {
            throw SourceHttpException(429, "GDELT local request budget exhausted.", Duration.ofMinutes(1))
        }
        val uri = URI(
            "$DOC_URL?query=${encode("$query $LANGUAGE_FILTER")}" +
                    "&mode=ArtList&format=json&maxrecords=$MAX_RECORDS&timespan=$TIMESPAN&sort=DateDesc",
        )
        return rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(uri)
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val DOC_URL = "https://api.gdeltproject.org/api/v2/doc/doc"
        private const val MAX_RECORDS = 75
        private const val TIMESPAN = "1d"
        private const val SEARCH_INTERVAL_MS = 5_000L
        private const val SEARCH_JITTER_MS = 500L
        private const val BUDGET_KEY = "gdelt:minute"
        private const val MINUTE_LIMIT = 10L

        private const val LANGUAGE_FILTER = "(sourcelang:english OR sourcelang:chinese)"
    }
}
