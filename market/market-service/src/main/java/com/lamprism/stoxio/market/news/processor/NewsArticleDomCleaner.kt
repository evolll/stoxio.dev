package com.lamprism.stoxio.market.news.processor

import java.net.URI
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Removes source chrome and promotion blocks before article text is rendered.
 *
 * @author RollW
 */
object NewsArticleDomCleaner {

    fun clean(document: Document) {
        removeBySelector(document, COMMON_NOISE_SELECTOR)
        for (selector in selectorsFor(document.baseUri())) {
            removeBySelector(document, selector)
        }
    }

    fun cleanCandidate(element: Element) {
        removeBySelector(element, COMMON_NOISE_SELECTOR)
        for (selector in selectorsFor(element.baseUri())) {
            removeBySelector(element, selector)
        }
    }

    private fun removeBySelector(element: Element, selector: String) {
        element.select(selector).forEach { node -> node.remove() }
    }

    private fun selectorsFor(baseUri: String): List<String> {
        val host = runCatching { URI(baseUri).host.orEmpty().lowercase() }.getOrDefault("")
        if (host.endsWith("sina.com.cn") || host.endsWith("sina.cn")) {
            return SINA_NOISE_SELECTORS
        }
        return emptyList()
    }

    private const val COMMON_NOISE_SELECTOR =
        "script, style, noscript, nav, header, footer, aside, form, iframe, figure, " +
                ".ad, .ads, .advertisement, .newsletter, .related, .recommend, .share, .social, .subscribe, " +
                ".editor, .author, .source, .statement, .disclaimer, .copyright, .app_download, .group-pic, " +
                "ins.sinaads, [data-ad-pdps], [data-pop-position], [data-sudaclick*=ad], " +
                "#article-botton-slide, #most_read, .top-banner"

    private val SINA_NOISE_SELECTORS = listOf(
        "blockquote.fincon_sfapp_pro",
        ".appendQr_wrap",
        ".article-editor",
        "#article-bottom",
        ".article-bottom",
        ".article-bottom-tg",
        ".article-botton-slide",
        ".slider-dot",
        ".vip-class",
        ".app-viplive",
        ".most-read",
        ".blk-wxfollow",
        ".page-tools",
        ".keywords",
        ".article-relzt",
        ".right-side-ad",
        ".seo_data_list",
        ".page-right-bar",
    )
}
