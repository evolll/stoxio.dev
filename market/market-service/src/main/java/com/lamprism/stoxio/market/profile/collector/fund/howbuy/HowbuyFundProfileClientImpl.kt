package com.lamprism.stoxio.market.profile.collector.fund.howbuy

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * REST client for Howbuy fund trade profile endpoints.
 *
 * @author RollW
 */
@Service
class HowbuyFundProfileClientImpl(
    private val httpClient: ExternalHttpClient,
) : HowbuyFundProfileClient {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    override fun getRateShow(code: String, context: SourceRequestContext?): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri(RATE_SHOW_URL) { builder ->
                    builder
                        .queryParam("fundCodes", code)
                        .queryParam("productType", PRODUCT_TYPE)
                        .queryParam("callback", JSONP_CALLBACK)
                        .build()
                }
                .header("Referer", "$PROFILE_PAGE_PREFIX$code/")
                .retrieve()
                .body<String>() ?: ""
        }

    companion object {
        private const val RATE_SHOW_URL = "https://trade.ehowbuy.com/cgi/query/queryfundrateshow.htm"
        private const val PROFILE_PAGE_PREFIX = "https://www.howbuy.com/fund/"
        private const val PRODUCT_TYPE = "1"
        private const val JSONP_CALLBACK = "success_jsonpCallback"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
