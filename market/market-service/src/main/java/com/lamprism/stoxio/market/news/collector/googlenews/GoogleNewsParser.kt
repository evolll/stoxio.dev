package com.lamprism.stoxio.market.news.collector.googlenews

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jsoup.nodes.Document
import org.springframework.stereotype.Component

/**
 * Parses a Google News RSS [Document] into [MarketNews] items.
 *
 * Each `<item>` carries a `<title>` of the form "Headline - Publisher", a `<link>`, a `<pubDate>` in
 * RFC-1123 form and a short `<description>`. The trailing " - Publisher" is split off the title so
 * the stored headline is clean and the publisher is folded into the source name. The description is
 * an HTML snippet, so its text is taken as the initial summary and body until a fuller article fetch
 * replaces it. Parsing is defensive: an item without a title or link is skipped.
 *
 * @author RollW
 */
@Component
class GoogleNewsParser(
    private val identifierGenerator: IdentifierGenerator,
) {

    fun parse(document: Document, category: NewsCategory, symbol: String?): List<MarketNews> {
        return document.select("item").mapNotNull { item -> parseItem(item, category, symbol) }
    }

    private fun parseItem(
        item: org.jsoup.nodes.Element,
        category: NewsCategory,
        symbol: String?,
    ): MarketNews? {
        val rawTitle = item.selectFirst("title")?.text()?.trim().orEmpty()
        if (rawTitle.isEmpty()) {
            return null
        }
        val url = item.selectFirst("link")?.text()?.trim()?.ifEmpty { null }
            ?: item.selectFirst("guid")?.text()?.trim()?.ifEmpty { null }
            ?: return null
        val (title, publisher) = splitTitle(rawTitle, item.selectFirst("source")?.text()?.trim())
        val description = stripHtml(item.selectFirst("description")?.text().orEmpty())
        val summary = description.ifEmpty { title }
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            symbol = symbol,
            title = title,
            summary = summarize(summary),
            content = summary,
            source = if (publisher.isNullOrEmpty()) SOURCE_NAME else "$SOURCE_NAME/$publisher",
            url = url,
            publishedAt = parsePublishedAt(item.selectFirst("pubDate")?.text()?.trim()),
        )
    }

    /**
     * Splits the trailing " - Publisher" off a Google News headline. The explicit `<source>` element,
     * when present, is preferred as the publisher and the suffix is stripped only when it matches it,
     * so a headline that genuinely contains " - " in its body is not truncated.
     */
    private fun splitTitle(rawTitle: String, sourceElement: String?): Pair<String, String?> {
        val separator = rawTitle.lastIndexOf(" - ")
        if (separator <= 0) {
            return rawTitle to sourceElement
        }
        val suffix = rawTitle.substring(separator + 3).trim()
        val head = rawTitle.substring(0, separator).trim()
        return if (!sourceElement.isNullOrEmpty() && !suffix.equals(sourceElement, ignoreCase = true)) {
            // The suffix is not the publisher, so keep the full title and use the explicit source.
            rawTitle to sourceElement
        } else {
            head to (sourceElement ?: suffix)
        }
    }

    private fun stripHtml(html: String): String {
        if (html.isEmpty()) {
            return ""
        }
        return html
            .replace("<[^>]*>".toRegex(), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    private fun summarize(content: String): String {
        return if (content.length <= SUMMARY_MAX_CHARS) {
            content
        } else {
            content.take(SUMMARY_MAX_CHARS).trimEnd() + "..."
        }
    }

    private fun parsePublishedAt(raw: String?): Instant {
        if (raw.isNullOrBlank()) {
            return Instant.now()
        }
        return runCatching {
            OffsetDateTime.parse(raw, RFC_1123).toInstant()
        }.getOrElse { Instant.now() }
    }

    companion object {
        private const val SOURCE_NAME = "googlenews"
        private const val SUMMARY_MAX_CHARS = 120
        private val RFC_1123: DateTimeFormatter =
            DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH)
    }
}
