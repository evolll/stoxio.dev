package com.lamprism.stoxio.market.profile.collector.fund.sina

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * REST client for Sina Finance fund profile pages.
 *
 * @author RollW
 */
@Service
class SinaFundProfileClientImpl(
    private val restClient: RestClient,
) : SinaFundProfileClient {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    override fun getProfilePage(code: String): String =
        rateLimiter.throttled {
            restClient.get()
                .uri("$PROFILE_PAGE_PREFIX$code$PROFILE_PAGE_SUFFIX")
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body<String>() ?: ""
        }

    override fun getDealRule(code: String): String =
        rateLimiter.throttled {
            restClient.get()
                .uri(DEAL_RULE_URL) { builder ->
                    builder
                        .queryParam("symbol", code)
                        .queryParam("format", JSON_FORMAT)
                        .build()
                }
                .header("Referer", "$PROFILE_PAGE_PREFIX$code$PROFILE_PAGE_SUFFIX")
                .retrieve()
                .body<String>() ?: ""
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
