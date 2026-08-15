package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.nio.charset.Charset
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's stock/index realtime quote feed.
 *
 * Sina serves per-symbol quotes from hq.sinajs.cn as a JavaScript assignment, for example:
 *
 *   var hq_str_sh600519="name,open,prevClose,last,high,low,bid,ask,volume,...,date,time,status";
 *
 * The endpoint rejects requests without a Sina Referer header. The payload is GBK-encoded because
 * the name field carries Chinese characters.
 *
 * Symbol prefixes:
 *   - A-shares Shanghai: sh600519
 *   - A-shares Shenzhen: sz000001
 *   - US stocks: gb_aapl
 *   - Indices: sh000001, sz399001
 *
 * @author RollW
 */
@Service
class SinaStockClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getQuote(sinaSymbol: String, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            val bytes = httpClient.get(context)
                .uri("$QUOTE_URL$sinaSymbol")
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(ByteArray::class.java) ?: return@throttled ""
            String(bytes, GBK)
        }

    companion object {
        private const val QUOTE_URL = "https://hq.sinajs.cn/?list="
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 250L
        private val GBK: Charset = Charset.forName("GBK")
    }
}
