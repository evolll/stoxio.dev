package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's domestic futures K-line endpoints.
 *
 * @author RollW
 */
@Service
class SinaFuturesKlineClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getDailyKline(contract: String, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri("$BASE_URL$CALLBACK/$DAILY_METHOD?symbol=${contract.uppercase()}")
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(String::class.java) ?: ""
        }

    fun getMinuteKline(contract: String, scale: Int, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri("$BASE_URL$CALLBACK/$MINUTE_METHOD?symbol=${contract.uppercase()}&type=$scale")
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val BASE_URL = "https://stock2.finance.sina.com.cn/futures/api/jsonp.php/"
        private const val CALLBACK = "var_future_kline"
        private const val DAILY_METHOD = "InnerFuturesNewService.getDailyKLine"
        private const val MINUTE_METHOD = "InnerFuturesNewService.getMinKLine"
        private const val SINA_REFERER = "https://vip.stock.finance.sina.com.cn/"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 200L
    }
}
