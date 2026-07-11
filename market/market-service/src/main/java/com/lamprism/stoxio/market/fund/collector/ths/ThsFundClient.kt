package com.lamprism.stoxio.market.fund.collector.ths

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * REST client for Tonghuashun fund NAV JavaScript payloads.
 *
 * @author RollW
 */
@Service
class ThsFundClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getFund(code: String): String? {
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(URI.create("$FUND_URL$code.js"))
                    .header("Referer", "https://fund.10jqka.com.cn/$code/")
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        }
    }

    companion object {
        private const val FUND_URL = "https://fund.10jqka.com.cn/data/js/fund_"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
