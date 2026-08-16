package com.lamprism.stoxio.market.news.collector.sina

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's public rolling news feed.
 *
 * @author RollW
 */
@Service
class SinaNewsClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches a page of finance roll news, returning the raw JSON body or an empty string on no
     * content.
     */
    fun fetchRoll(pageSize: Int, context: SourceRequestContext? = null): String {
        val uri = URI(
            FEED_URL +
                    "?pageid=" + PAGE_ID +
                    "&lid=" + LID +
                    "&num=" + pageSize +
                    "&page=1" +
                    "&_=" + System.currentTimeMillis(),
        )
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(
                    uri = uri,
                    context = context,
                    headers = mapOf("Referer" to SINA_REFERER),
                ),
            ).requireResponse().bodyAsString()
        }.getOrNull() ?: ""
    }

    companion object {
        private const val FEED_URL = "https://feed.mix.sina.com.cn/api/roll/get"
        private const val PAGE_ID = "153"
        private const val LID = "2509"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
