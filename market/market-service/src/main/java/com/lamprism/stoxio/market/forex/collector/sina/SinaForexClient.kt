package com.lamprism.stoxio.market.forex.collector.sina

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import java.nio.charset.Charset
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's forex quote and minute K-line endpoints.
 *
 * @author RollW
 */
@Service
class SinaForexClient(
    private val httpClient: ExternalHttpClient,
) {

    fun getQuote(symbol: String, context: SourceRequestContext? = null): String {
        val bytes = httpClient.get(context)
            .uri("$QUOTE_URL$symbol")
            .header("Referer", SINA_REFERER)
            .retrieve()
            .body(ByteArray::class.java) ?: return ""
        return String(bytes, GBK)
    }

    fun getMinuteKline(
        symbol: String,
        scale: Int,
        datalen: Int,
        context: SourceRequestContext? = null,
    ): String =
        httpClient.get(context)
            .uri(KLINE_URL) { builder ->
                builder
                    .queryParam("symbol", symbol)
                    .queryParam("scale", scale)
                    .queryParam("datalen", datalen)
                    .build()
            }
            .header("Referer", SINA_REFERER)
            .retrieve()
            .body(String::class.java) ?: ""

    companion object {
        private const val QUOTE_URL = "https://hq.sinajs.cn/?list="
        private const val KLINE_URL =
            "https://vip.stock.finance.sina.com.cn/forex/api/jsonp.php/SINAFINANCE=/NewForexService.getMinKline"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private val GBK: Charset = Charset.forName("GBK")
    }
}
