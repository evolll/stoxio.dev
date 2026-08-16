package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's domestic futures realtime quote feed.
 *
 * Sina serves per-contract futures quotes from hq.sinajs.cn under the "nf_" prefix as a small
 * JavaScript assignment, for example:
 *
 *   var hq_str_nf_RB2510="name,time,open,high,low,last_close,bid,ask,current_price,...";
 *
 * The endpoint rejects requests whose Referer is not a Sina host, so the shared client's default
 * EastMoney Referer is overridden per call. This is the upstream behind AKShare's futures_zh_spot.
 *
 * @author RollW
 */
@Service
class SinaFuturesClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches the raw realtime quote line for the futures [contract], for example "RB2510".
     *
     * @param contract the futures contract code
     * @return the raw response body (a JavaScript assignment), or an empty string on no content
     */
    fun getRealtimeQuote(contract: String, context: SourceRequestContext? = null): String =
        sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                URI.create("$QUOTE_URL$NF_PREFIX${contract.uppercase()}"),
                context,
                headers = mapOf("Referer" to SINA_REFERER),
            ),
        ).requireResponse().bodyAsString()

    companion object {
        private const val QUOTE_URL = "https://hq.sinajs.cn/?list="
        private const val NF_PREFIX = "nf_"
        private const val SINA_REFERER = "https://vip.stock.finance.sina.com.cn/"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 250L
    }
}
