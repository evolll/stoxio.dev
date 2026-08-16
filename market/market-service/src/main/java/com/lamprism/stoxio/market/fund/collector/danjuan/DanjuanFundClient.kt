package com.lamprism.stoxio.market.fund.collector.danjuan

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.springframework.stereotype.Service

/**
 * REST client for Danjuan fund detail.
 *
 * @author RollW
 */
@Service
class DanjuanFundClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getDetail(code: String, context: SourceRequestContext? = null): String? {
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(URI.create("$DETAIL_URL$code"), context),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    companion object {
        private const val DETAIL_URL = "https://danjuanfunds.com/djapi/fund/detail/"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
