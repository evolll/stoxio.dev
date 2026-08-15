package com.lamprism.stoxio.market.upstream.eastmoney

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for the EastMoney search suggest API (searchapi.eastmoney.com).
 *
 * This is the same API used by AKShare and EastMoney's web search box. It returns matching
 * instruments by code or name with market/exchange metadata, without needing to fetch the
 * entire catalog upfront.
 *
 * @author RollW
 */
@Service
class EastMoneyDiscoveryClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Search for instruments matching the given keyword.
     *
     * @param keyword the search term (stock code, name, or pinyin)
     * @param count max number of results
     * @return raw JSON response body
     */
    fun search(keyword: String, count: Int = 20): String =
        rateLimiter.throttled {
            restClient.get()
                .uri(SEARCH_URL) { builder ->
                    builder
                        .queryParam("input", keyword)
                        .queryParam("type", "14")
                        .queryParam("token", SEARCH_TOKEN)
                        .queryParam("count", count)
                        .build()
                }
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val SEARCH_URL = "https://searchapi.eastmoney.com/api/suggest/get"
        private const val SEARCH_TOKEN = "D43BF722C8E33BDC906FB84D85E326E8"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 200L
    }
}
