package com.lamprism.stoxio.market.profile.collector.fund.howbuy

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for Howbuy fund trade profile endpoints.
 *
 * @author RollW
 */
@Service
class HowbuyFundProfileClientImpl(
    private val sourceDefenseChain: SourceDefenseChain,
) : HowbuyFundProfileClient {

    override fun getRateShow(code: String, context: SourceRequestContext?): String {
        val uri = UriComponentsBuilder.fromUriString(RATE_SHOW_URL)
            .queryParam("fundCodes", code)
            .queryParam("productType", PRODUCT_TYPE)
            .queryParam("callback", JSONP_CALLBACK)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf("Referer" to "$PROFILE_PAGE_PREFIX$code/"),
            ),
        ).requireResponse().bodyAsString()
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
