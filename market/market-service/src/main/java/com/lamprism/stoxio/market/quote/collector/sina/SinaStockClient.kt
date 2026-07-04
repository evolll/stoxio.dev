package com.lamprism.stoxio.market.quote.collector.sina

import java.nio.charset.Charset
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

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
    private val restClient: RestClient,
) {

    fun getQuote(sinaSymbol: String): String {
        val bytes = restClient.get()
            .uri("$QUOTE_URL$sinaSymbol")
            .header("Referer", SINA_REFERER)
            .retrieve()
            .body(ByteArray::class.java) ?: return ""
        return String(bytes, GBK)
    }

    companion object {
        private const val QUOTE_URL = "https://hq.sinajs.cn/?list="
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private val GBK: Charset = Charset.forName("GBK")
    }
}
