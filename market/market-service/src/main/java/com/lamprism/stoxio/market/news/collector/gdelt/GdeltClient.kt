package com.lamprism.stoxio.market.news.collector.gdelt

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service

/**
 * REST client for the GDELT DOC 2.0 article-search API (api.gdeltproject.org).
 *
 * GDELT indexes global news in 65+ languages with no API key. The DOC endpoint in ArtList mode
 * returns matching articles as JSON. GDELT rate-limits aggressively (HTTP 429 with "limit requests
 * to one every 5 seconds"), so the unified host rate-limit policy keeps the cadence under that ceiling.
 *
 * Search queries are scoped to English and Chinese via `sourcelang` filters. The shared news
 * pipeline handles article body extraction after final item selection.
 *
 * @author RollW
 */
@Service
class GdeltClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Searches GDELT for [query] over the recent window, filtered to English + Chinese, returning
     * the raw JSON body, or null when the request fails.
     */
    fun searchArticles(query: String, context: SourceRequestContext? = null): String? {
        val uri = URI(
            "$DOC_URL?query=${encode("$query $LANGUAGE_FILTER")}" +
                    "&mode=ArtList&format=json&maxrecords=$MAX_RECORDS&timespan=$TIMESPAN&sort=DateDesc",
        )
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri = uri, context = context),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val DOC_URL = "https://api.gdeltproject.org/api/v2/doc/doc"
        private const val MAX_RECORDS = 75
        private const val TIMESPAN = "1d"
        private const val SEARCH_INTERVAL_MS = 5_000L
        private const val SEARCH_JITTER_MS = 500L

        private const val LANGUAGE_FILTER = "(sourcelang:english OR sourcelang:chinese)"
    }
}
