package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's K-line data API.
 *
 * Returns JSON arrays of OHLCV bars:
 *
 *   [{"day":"2024-01-02","open":"17.90","high":"18.10","low":"17.80","close":"18.05","volume":"12345"}, ...]
 *
 * Symbol format follows hq.sinajs.cn conventions (e.g. sh600519, sz000001).
 *
 * Scale values: 5=5min, 15=15min, 30=30min, 60=60min, 240=daily.
 *
 * @author RollW
 */
@Service
class SinaKlineClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getKline(
        sinaSymbol: String,
        scale: Int,
        datalen: Int,
        context: SourceRequestContext? = null,
    ): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri(KLINE_URL) { builder ->
                    builder
                        .queryParam("symbol", sinaSymbol)
                        .queryParam("scale", scale)
                        .queryParam("ma", "no")
                        .queryParam("datalen", datalen)
                        .build()
                }
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val KLINE_URL =
            "https://quotes.sina.cn/cn/api/jsonp_v2.php/=/CN_MarketDataService.getKLineData"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 250L
    }
}
