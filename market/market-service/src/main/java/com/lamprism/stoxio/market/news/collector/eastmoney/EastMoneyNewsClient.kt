package com.lamprism.stoxio.market.news.collector.eastmoney

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * REST client for the EastMoney news feed (JSONP endpoint).
 *
 * Uses the same JSONP API as AKShare's stock_news_em:
 * https://search-api-web.eastmoney.com/search/jsonp
 *
 * The response is wrapped in a jQuery callback, e.g.:
 * jQuery123({"result":{"cmsArticleWebOld":[...]}})
 *
 * @author RollW
 */
@Service
class EastMoneyNewsClient(
    private val httpClient: ExternalHttpClient,
    private val objectMapper: ObjectMapper,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches a page of news items matching [keyword].
     *
     * @param keyword the search term, for example a stock code such as "600519" or "AAPL"
     * @param pageSize the maximum number of items to request
     * @return the unwrapped JSON body (without jQuery wrapper)
     */
    fun searchNews(
        keyword: String,
        pageSize: Int,
        context: SourceRequestContext? = null,
    ): String {
        val innerParam = mapOf(
            "uid" to "",
            "keyword" to keyword,
            "type" to listOf("cmsArticleWebOld"),
            "client" to "web",
            "clientType" to "web",
            "clientVersion" to "curr",
            "param" to mapOf(
                "cmsArticleWebOld" to mapOf(
                    "searchScope" to "default",
                    "sort" to "default",
                    "pageIndex" to 1,
                    "pageSize" to pageSize,
                    "preTag" to "<em>",
                    "postTag" to "</em>",
                )
            )
        )
        val paramJson = objectMapper.writeValueAsString(innerParam)
        // Build URI manually to avoid Spring template expansion of {} in JSON
        val uri = URI(
            SEARCH_URL +
                    "?cb=" + CALLBACK +
                    "&param=" + URLEncoder.encode(paramJson, Charsets.UTF_8) +
                    "&_=" + System.currentTimeMillis()
        )
        val raw = rateLimiter.throttled {
            httpClient.get(context)
                .uri(uri)
                .retrieve()
                .body(String::class.java) ?: ""
        }
        // Strip jQuery callback wrapper: jQuery123(...) -> {...}
        return unwrapJsonp(raw)
    }

    private fun unwrapJsonp(text: String): String {
        val start = text.indexOf('(')
        val end = text.lastIndexOf(')')
        if (start !in 0..<end) {
            return text
        }
        return text.substring(start + 1, end)
    }

    companion object {
        private const val SEARCH_URL = "https://search-api-web.eastmoney.com/search/jsonp"
        private const val CALLBACK = "jQuery123"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
