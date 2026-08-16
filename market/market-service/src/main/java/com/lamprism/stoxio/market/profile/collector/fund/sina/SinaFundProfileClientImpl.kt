package com.lamprism.stoxio.market.profile.collector.fund.sina

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for Sina Finance fund profile pages.
 *
 * @author RollW
 */
@Service
class SinaFundProfileClientImpl(
    private val sourceDefenseChain: SourceDefenseChain,
) : SinaFundProfileClient {

    override fun getProfilePage(code: String, context: SourceRequestContext?): String =
        sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = URI("$PROFILE_PAGE_PREFIX$code$PROFILE_PAGE_SUFFIX"),
                context = context,
                headers = mapOf("Referer" to SINA_REFERER),
            ),
        ).requireResponse().bodyAsString()

    override fun getDealRule(code: String, context: SourceRequestContext?): String {
        val uri = UriComponentsBuilder.fromUriString(DEAL_RULE_URL)
            .queryParam("symbol", code)
            .queryParam("format", JSON_FORMAT)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf("Referer" to "$PROFILE_PAGE_PREFIX$code$PROFILE_PAGE_SUFFIX"),
            ),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val DEAL_RULE_URL =
            "https://stock.finance.sina.com.cn/fundInfo/api/openapi.php/FdFundService.getDealRule"
        private const val PROFILE_PAGE_PREFIX = "https://finance.sina.com.cn/fund/quotes/"
        private const val PROFILE_PAGE_SUFFIX = "/bc.shtml"
        private const val JSON_FORMAT = "json"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
