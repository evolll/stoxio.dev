package com.lamprism.stoxio.market.news.collector

import com.lamprism.stoxio.market.news.processor.NewsTextNormalizer
import org.jsoup.Jsoup

/**
 * Normalizes cheap feed snippets before the full news pipeline fetches article bodies.
 *
 * @author RollW
 */
object NewsSnippetCleaner {

    fun clean(raw: String): String {
        if (raw.isBlank()) {
            return ""
        }
        val text = if (looksLikeHtml(raw)) {
            Jsoup.parse(raw).text()
        } else {
            raw
        }
        return NewsTextNormalizer.collapseWhitespace(text).trim()
    }

    private fun looksLikeHtml(raw: String): Boolean {
        return raw.contains('<') && raw.contains('>')
    }

}
