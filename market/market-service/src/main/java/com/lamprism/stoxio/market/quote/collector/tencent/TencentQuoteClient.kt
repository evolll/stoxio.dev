package com.lamprism.stoxio.market.quote.collector.tencent

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.nio.charset.Charset
import org.springframework.stereotype.Service

/**
 * REST client for the Tencent Finance real-time quote API (qt.gtimg.cn).
 *
 * Used as a fallback when EastMoney's push2 quote endpoint is unreachable. The API returns a single
 * line such as:
 * ```
 * v_sh000001="1~name~code~last~prevClose~open~...~yyyyMMddHHmmss~change~changePercent~high~low~...";
 * ```
 * Fields are tilde-separated; numeric values are plain decimals (no scaling).
 *
 * Symbol format (produced by [TencentSymbolFormat]):
 * - Chinese A-shares: `sh600519`, `sz000001`
 * - Indices: `sh000001`
 * - HK stocks: `hk00700`
 *
 * The payload is GBK-encoded because the name field carries Chinese characters. RestClient would
 * decode the body as UTF-8 by default and corrupt those characters, so the body is fetched as raw
 * bytes and decoded with GBK here.
 *
 * @author RollW
 */
@Service
class TencentQuoteClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the raw quote line for the given Tencent-format symbol.
     *
     * @param tencentSymbol e.g. "sh600519", "hk00700"
     * @return the GBK-decoded response line, or an empty string when the body is absent
     */
    fun getQuote(tencentSymbol: String, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            // The symbol is the literal value of the "q" query parameter (qt.gtimg.cn/q=sh600519), so
            // it is appended directly rather than added via queryParam, which would re-escape the "=".
            val bytes = httpClient.get(context)
                .uri("$QUOTE_URL$tencentSymbol")
                .retrieve()
                .body(ByteArray::class.java) ?: return@throttled ""
            String(bytes, GBK)
        }

    companion object {
        private const val QUOTE_URL = "https://qt.gtimg.cn/q="
        private const val MIN_REQUEST_INTERVAL_MS = 300L
        private const val REQUEST_JITTER_MS = 150L
        private val GBK: Charset = Charset.forName("GBK")
    }
}
