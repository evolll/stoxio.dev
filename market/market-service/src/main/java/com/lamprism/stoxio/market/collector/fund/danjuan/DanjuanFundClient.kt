package com.lamprism.stoxio.market.collector.fund.danjuan

import com.lamprism.stoxio.market.collector.RateLimiter
import java.net.URI
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * REST client for Danjuan fund detail.
 *
 * @author RollW
 */
@Service
class DanjuanFundClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = RateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getDetail(code: String): String? {
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(URI.create("$DETAIL_URL$code"))
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        }
    }

    companion object {
        private const val DETAIL_URL = "https://danjuanfunds.com/djapi/fund/detail/"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
