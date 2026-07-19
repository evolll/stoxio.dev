package com.lamprism.stoxio.market.profile.collector.futures.sina

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.nio.charset.Charset
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * Fetches domestic futures contract detail pages from Sina Finance.
 *
 * @author RollW
 */
@Service
class SinaFuturesContractSpecClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getContractPage(contract: String): String =
        rateLimiter.throttled {
            val bytes = restClient.get()
                .uri("$PAGE_URL${contract.uppercase()}$PAGE_SUFFIX")
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(ByteArray::class.java)
                ?: return@throttled ""
            String(bytes, PAGE_CHARSET)
        }

    companion object {
        private const val PAGE_URL = "https://finance.sina.com.cn/futures/quotes/"
        private const val PAGE_SUFFIX = ".shtml"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private const val MIN_REQUEST_INTERVAL_MS = 1000L
        private const val REQUEST_JITTER_MS = 300L
        private val PAGE_CHARSET: Charset = Charset.forName("GB2312")
    }
}
