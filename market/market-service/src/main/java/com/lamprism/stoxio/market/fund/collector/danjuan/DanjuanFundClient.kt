package com.lamprism.stoxio.market.fund.collector.danjuan

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import org.springframework.stereotype.Service
import org.springframework.web.client.body

/**
 * REST client for Danjuan fund detail.
 *
 * @author RollW
 */
@Service
class DanjuanFundClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getDetail(code: String, context: SourceRequestContext? = null): String? {
        return rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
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
