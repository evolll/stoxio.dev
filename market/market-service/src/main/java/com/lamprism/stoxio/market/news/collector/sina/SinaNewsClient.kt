package com.lamprism.stoxio.market.news.collector.sina

import java.net.URI
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for Sina Finance's public rolling news feed.
 *
 * @author RollW
 */
@Service
class SinaNewsClient(
    private val restClient: RestClient,
) {

    /**
     * Fetches a page of finance roll news, returning the raw JSON body or an empty string on no
     * content.
     */
    fun fetchRoll(pageSize: Int): String {
        val uri = URI(
            FEED_URL +
                    "?pageid=" + PAGE_ID +
                    "&lid=" + LID +
                    "&num=" + pageSize +
                    "&page=1" +
                    "&_=" + System.currentTimeMillis(),
        )
        return runCatching {
            restClient.get()
                .uri(uri)
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(String::class.java)
        }.getOrNull() ?: ""
    }

    companion object {
        private const val FEED_URL = "https://feed.mix.sina.com.cn/api/roll/get"
        private const val PAGE_ID = "153"
        private const val LID = "2509"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
    }
}
