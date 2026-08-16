package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for EastMoney mobile fund position disclosures.
 *
 * @author RollW
 */
@Service
class EastMoneyFundPositionClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getPositions(code: String, context: SourceRequestContext? = null): String {
        val uri = UriComponentsBuilder.fromUriString(POSITION_URL)
            .queryParam("FCODE", code)
            .queryParam("deviceid", "web")
            .queryParam("plat", "Iphone")
            .queryParam("product", "EFund")
            .queryParam("version", "6.8.0")
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf(
                    HttpHeaders.USER_AGENT to MOBILE_USER_AGENT,
                    HttpHeaders.REFERER to "https://h5.1234567.com.cn/app/fund-details/?fCode=$code",
                    HttpHeaders.ORIGIN to "https://h5.1234567.com.cn",
                ),
            ),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val POSITION_URL = "https://fundmobapi.eastmoney.com/FundMNewApi/FundMNInverstPositionNew"
        private const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
