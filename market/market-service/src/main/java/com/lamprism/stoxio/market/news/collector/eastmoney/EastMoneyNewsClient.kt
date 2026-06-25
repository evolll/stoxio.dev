package com.lamprism.stoxio.market.news.collector.eastmoney

import org.jsoup.Jsoup
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient
import tools.jackson.databind.ObjectMapper

/**
 * REST client for the EastMoney news feed (JSONP endpoint).
 *
 * Uses the same JSONP API as AKShare's stock_news_em:
 * https://search-api-web.eastmoney.com/search/jsonp
 *
 * The response is wrapped in a jQuery callback, e.g.:
 * jQuery123({"result":{"cmsArticleWebOld":[...]}})
 *
 * @author RollW
 */
@Service
class EastMoneyNewsClient(
    private val restClient: RestClient,
    private val objectMapper: ObjectMapper,
) {

    /**
     * Fetches a page of news items matching [keyword].
     *
     * @param keyword the search term, for example a stock code such as "600519" or "AAPL"
     * @param pageSize the maximum number of items to request
     * @return the unwrapped JSON body (without jQuery wrapper)
     */
    fun searchNews(keyword: String, pageSize: Int): String {
        val innerParam = mapOf(
            "uid" to "",
            "keyword" to keyword,
            "type" to listOf("cmsArticleWebOld"),
            "client" to "web",
            "clientType" to "web",
            "clientVersion" to "curr",
            "param" to mapOf(
                "cmsArticleWebOld" to mapOf(
                    "searchScope" to "default",
                    "sort" to "default",
                    "pageIndex" to 1,
                    "pageSize" to pageSize,
                    "preTag" to "<em>",
                    "postTag" to "</em>",
                )
            )
        )
        val paramJson = objectMapper.writeValueAsString(innerParam)
        // Build URI manually to avoid Spring template expansion of {} in JSON
        val uri = java.net.URI(
            SEARCH_URL +
                    "?cb=" + CALLBACK +
                    "&param=" + java.net.URLEncoder.encode(paramJson, Charsets.UTF_8) +
                    "&_=" + System.currentTimeMillis()
        )
        val raw = restClient.get()
            .uri(uri)
            .retrieve()
            .body(String::class.java) ?: ""
        // Strip jQuery callback wrapper: jQuery123(...) -> {...}
        return unwrapJsonp(raw)
    }

    private fun unwrapJsonp(text: String): String {
        val start = text.indexOf('(')
        val end = text.lastIndexOf(')')
        if (start !in 0..<end) {
            return text
        }
        return text.substring(start + 1, end)
    }

    /**
     * Fetches the full article body from [url] and returns it as clean Markdown, or null when the
     * page cannot be read or carries no article container.
     */
    fun fetchArticleContent(url: String): String? {
        if (url.isEmpty()) {
            return null
        }
        val html = runCatching {
            restClient.get()
                .uri(java.net.URI(url))
                .retrieve()
                .body(String::class.java)
        }.getOrNull() ?: return null
        return extractContent(html, url)
    }

    /**
     * Parses the page, isolates the EastMoney article container, drops non-content nodes (scripts,
     * styles, embedded ads) and renders the remaining subtree to Markdown. Using a DOM means nested
     * containers are walked in full rather than cut at the first closing tag.
     *
     * Several container selectors are tried in order and the first non-empty match wins, because the
     * container differs across EastMoney channels: the finance article body is `#ContentBody` (class
     * `txtinfos`), while other channels use `.txtinfos`, `.article-body`, `#post_content` or
     * `.newsContent`. Trying candidates in turn keeps the body fetch working when a single channel
     * changes its markup, instead of silently falling back to the summary.
     */
    private fun extractContent(html: String, baseUri: String): String? {
        val document = runCatching { Jsoup.parse(html, baseUri) }.getOrNull()
        if (document == null) {
            logger.debug("EastMoney article HTML parse failed for {}", baseUri)
            return null
        }
        for (selector in CONTENT_SELECTORS) {
            val body = document.selectFirst(selector) ?: continue
            body.select(NOISE_SELECTOR).forEach { node ->
                node.remove()
            }
            val markdown = ArticleMarkdownRenderer.render(body)
            if (markdown.isNotEmpty()) {
                return markdown
            }
        }
        logger.debug("EastMoney article body extraction: no selector matched for {} (tried {} selectors)", baseUri, CONTENT_SELECTORS.size)
        return null
    }

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyNewsClient::class.java)
        private const val SEARCH_URL = "https://search-api-web.eastmoney.com/search/jsonp"
        private const val CALLBACK = "jQuery123"

        /**
         * Article container selectors ordered most-specific first. `#ContentBody` is the finance
         * channel body; the rest cover the other EastMoney channels seen in the news feed. The tail
         * selectors are generic fallbacks for channels that wrap the body in a `content`/`main`/`detail`
         * container, tried only after the specific ones so a channel markup change still yields a body
         * instead of silently falling back to the summary.
         */
        private val CONTENT_SELECTORS = listOf(
            "#ContentBody",
            ".txtinfos",
            ".article-body",
            "#post_content",
            ".newsContent",
            ".article-content",
            ".Body",
            "#articleContent",
            ".detail-body",
            "article",
            "main",
        )

        /**
         * Non-content nodes removed before rendering. Beyond scripts and embedded media this also
         * drops the recurring EastMoney boilerplate (related-reading lists, share bars, disclaimer and
         * editor-signature footers) so it never leaks into the stored body.
         */
        private const val NOISE_SELECTOR =
            "script, style, .b-medias, .em_media, .res-edit, insert, " +
                    ".relate, .related, .recommend, .share, .b-share, .copyright, .disclaimer, " +
                    ".editor, .responsibility, .author, .source, .statement, .ad, .advertisement"
    }
}
