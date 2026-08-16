package com.lamprism.stoxio.market.fund.collector.ths

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.springframework.stereotype.Service

/**
 * REST client for Tonghuashun fund NAV JavaScript payloads.
 *
 * @author RollW
 */
@Service
class ThsFundClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getFund(code: String, context: SourceRequestContext? = null): String? {
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(
                    URI.create("$FUND_URL$code.js"),
                    context,
                    headers = mapOf("Referer" to "https://fund.10jqka.com.cn/$code/"),
                ),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    companion object {
        private const val FUND_URL = "https://fund.10jqka.com.cn/data/js/fund_"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
