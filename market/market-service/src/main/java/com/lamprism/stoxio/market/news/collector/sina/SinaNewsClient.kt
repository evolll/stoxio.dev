package com.lamprism.stoxio.market.news.collector.sina

import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for Sina Finance's public rolling news feed and article pages.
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

    /**
     * Fetches and extracts the article body from a Sina news [url]. Returns the plain text content,
     * or null when the page cannot be read or the article container is not found.
     */
    fun fetchArticleContent(url: String): String? {
        if (url.isEmpty()) {
            return null
        }
        val html = runCatching {
            restClient.get()
                .uri(URI(url))
                .retrieve()
                .body(String::class.java)
        }.getOrNull() ?: return null
        return extractContent(html, url)
    }

    private fun extractContent(html: String, baseUri: String): String? {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull() ?: return null
        for (selector in CONTENT_SELECTORS) {
            val body = document.selectFirst(selector) ?: continue
            body.select(NOISE_SELECTOR).forEach { it.remove() }
            val text = body.text().trim()
            if (text.isNotEmpty()) {
                return text
            }
        }
        return null
    }

    companion object {
        private const val FEED_URL = "https://feed.mix.sina.com.cn/api/roll/get"
        private const val PAGE_ID = "153"
        private const val LID = "2509"
        private const val SINA_REFERER = "https://finance.sina.com.cn"

        private val CONTENT_SELECTORS = listOf(
            "#artibody",
            ".article-content",
            "#article",
            ".art_content",
            "article",
        )

        private const val NOISE_SELECTOR =
            "script, style, .article-editor, .article-source, .sina-sign, " +
                    ".appendQr_wrap, .app_download, .group-pic, .img_wrapper"
    }
}
