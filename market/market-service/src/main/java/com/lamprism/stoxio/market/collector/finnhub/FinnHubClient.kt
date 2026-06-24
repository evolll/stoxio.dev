package com.lamprism.stoxio.market.collector.finnhub

import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for the FinnHub stock API (finnhub.io).
 *
 * Only the free-tier endpoints are used. The realtime quote endpoint (`/quote`) and the news
 * endpoints are free; the candle endpoints became premium and return 403 on a free key, so candles
 * are served by other collectors instead. The API key is supplied per call rather than held on the
 * client so a runtime config change takes effect without rebuilding the bean.
 *
 * @author RollW
 */
@Service
class FinnHubClient(
    private val restClient: RestClient,
) {

    /**
     * Fetches the realtime quote for [symbol] (a US ticker such as "AAPL"), returning the raw JSON
     * body, or null when the request fails. [apiKey] is the FinnHub token.
     */
    fun getQuote(symbol: String, apiKey: String): String? {
        return get("$BASE_URL/quote?symbol=${encode(symbol)}&token=${encode(apiKey)}")
    }

    /**
     * Fetches company news for [symbol] published between [from] and [to] (both `YYYY-MM-DD`),
     * returning the raw JSON array body, or null on failure.
     */
    fun getCompanyNews(symbol: String, from: String, to: String, apiKey: String): String? {
        return get(
            "$BASE_URL/company-news?symbol=${encode(symbol)}" +
                    "&from=${encode(from)}&to=${encode(to)}&token=${encode(apiKey)}",
        )
    }

    /**
     * Fetches the general/market news feed for [category] (one of general, forex, crypto, merger),
     * returning the raw JSON array body, or null on failure.
     */
    fun getMarketNews(category: String, apiKey: String): String? {
        return get("$BASE_URL/news?category=${encode(category)}&token=${encode(apiKey)}")
    }

    private fun get(url: String): String? {
        return runCatching {
            restClient.get()
                .uri(URI(url))
                .retrieve()
                .body(String::class.java)
        }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val BASE_URL = "https://finnhub.io/api/v1"
    }
}
