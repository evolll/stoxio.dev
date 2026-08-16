package com.lamprism.stoxio.market.forex.collector.sina

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.nio.charset.Charset
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for Sina Finance's forex quote and minute K-line endpoints.
 *
 * @author RollW
 */
@Service
class SinaForexClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getQuote(symbol: String, context: SourceRequestContext? = null): String {
        val response = sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                URI("$QUOTE_URL$symbol"),
                context,
                mapOf("Referer" to SINA_REFERER),
            ),
        ).requireResponse()
        return String(response.body, GBK)
    }

    fun getMinuteKline(
        symbol: String,
        scale: Int,
        datalen: Int,
        context: SourceRequestContext? = null,
    ): String {
        val uri = UriComponentsBuilder.fromUriString(KLINE_URL)
            .queryParam("symbol", symbol)
            .queryParam("scale", scale)
            .queryParam("datalen", datalen)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(uri, context, mapOf("Referer" to SINA_REFERER)),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val QUOTE_URL = "https://hq.sinajs.cn/?list="
        private const val KLINE_URL =
            "https://vip.stock.finance.sina.com.cn/forex/api/jsonp.php/SINAFINANCE=/NewForexService.getMinKline"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private val GBK: Charset = Charset.forName("GBK")
    }
}
