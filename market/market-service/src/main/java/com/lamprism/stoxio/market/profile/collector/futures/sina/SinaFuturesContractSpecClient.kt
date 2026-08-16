package com.lamprism.stoxio.market.profile.collector.futures.sina

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.nio.charset.Charset
import org.springframework.stereotype.Service

/**
 * Fetches domestic futures contract detail pages from Sina Finance.
 *
 * @author RollW
 */
@Service
class SinaFuturesContractSpecClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getContractPage(contract: String, context: SourceRequestContext? = null): String {
        val bytes = sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = URI("$PAGE_URL${contract.uppercase()}$PAGE_SUFFIX"),
                context = context,
                headers = mapOf("Referer" to SINA_REFERER),
            ),
        ).requireResponse().body
        return String(bytes, PAGE_CHARSET)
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
