package com.lamprism.stoxio.market.profile.collector.fund.eastmoney

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.springframework.stereotype.Service

/**
 * REST client for EastMoney F10 fund profile pages.
 *
 * @author RollW
 */
@Service
class EastMoneyFundProfileClientImpl(
    private val sourceDefenseChain: SourceDefenseChain,
) : EastMoneyFundProfileClient {

    override fun getFeePage(code: String, context: SourceRequestContext?): String =
        sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = URI("$FEE_PAGE_URL$code.html"),
                context = context,
            ),
        ).requireResponse().bodyAsString()

    companion object {
        private const val FEE_PAGE_URL = "https://fundf10.eastmoney.com/jjfl_"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 200L
    }
}
