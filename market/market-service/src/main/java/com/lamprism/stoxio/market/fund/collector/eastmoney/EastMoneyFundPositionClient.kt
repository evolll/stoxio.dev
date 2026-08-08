package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Service

/**
 * REST client for EastMoney mobile fund position disclosures.
 *
 * @author RollW
 */
@Service
class EastMoneyFundPositionClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getPositions(code: String, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri(POSITION_URL) { builder ->
                    builder
                        .queryParam("FCODE", code)
                        .queryParam("deviceid", "web")
                        .queryParam("plat", "Iphone")
                        .queryParam("product", "EFund")
                        .queryParam("version", "6.8.0")
                        .build()
                }
                .header(HttpHeaders.USER_AGENT, MOBILE_USER_AGENT)
                .header(HttpHeaders.REFERER, "https://h5.1234567.com.cn/app/fund-details/?fCode=$code")
                .header(HttpHeaders.ORIGIN, "https://h5.1234567.com.cn")
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val POSITION_URL = "https://fundmobapi.eastmoney.com/FundMNewApi/FundMNInverstPositionNew"
        private const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
