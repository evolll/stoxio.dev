package com.lamprism.stoxio.market.profile.collector.fund.eastmoney

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * REST client for EastMoney F10 fund profile pages.
 *
 * @author RollW
 */
@Service
class EastMoneyFundProfileClientImpl(
    private val httpClient: ExternalHttpClient,
) : EastMoneyFundProfileClient {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    override fun getFeePage(code: String, context: SourceRequestContext?): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri("$FEE_PAGE_URL$code.html")
                .retrieve()
                .body<String>() ?: ""
        }

    companion object {
        private const val FEE_PAGE_URL = "https://fundf10.eastmoney.com/jjfl_"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 200L
    }
}
