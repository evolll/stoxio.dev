package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's Hong Kong realtime quote feed.
 *
 * Sina serves per-symbol Hong Kong quotes from hq.sinajs.cn as a small JavaScript assignment, for
 * example:
 *
 *   var hq_str_rt_hkXXXXX="name_cn,name_en,open,prevClose,high,low,last,...";
 *
 * The endpoint rejects requests whose Referer is not a Sina host, so the shared client's default
 * EastMoney Referer is overridden per call here. This is the same upstream behind AKShare's
 * stock_hk realtime helpers.
 *
 * @author RollW
 */
@Service
class SinaHkClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the raw realtime quote line for the Hong Kong listing [code], for example "00700".
     *
     * @param code the Hong Kong stock code, zero-padded as listed (for example "00700")
     * @return the raw response body (a JavaScript assignment), or an empty string on no content
     */
    fun getRealtimeQuote(code: String, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri("$QUOTE_URL$RT_HK_PREFIX$code")
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val QUOTE_URL = "https://hq.sinajs.cn/?list="
        private const val RT_HK_PREFIX = "rt_hk"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 250L
    }
}
