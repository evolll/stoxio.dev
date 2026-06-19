package com.lamprism.stoxio.market.news.collector.sina

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import java.time.Instant
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Sina Finance roll-feed JSON into normalized news items.
 *
 * Parsing is defensive: the feed shape is not contractually stable, so a malformed body yields an
 * empty list and an item missing a title is skipped rather than aborting the batch. The roll feed
 * carries only a headline and a short intro, not the full body, so content falls back to the intro
 * (the article page fetch that EastMoney needs is not performed for Sina here).
 *
 * @author RollW
 */
@Component
class SinaNewsParser(
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
) {

    /**
     * Parses [body] into up to the feed's worth of items for [category].
     */
    fun parse(body: String, category: NewsCategory): List<MarketNews> {
        if (body.isBlank()) {
            return emptyList()
        }
        val items = readItems(body) ?: return emptyList()
        return items.mapNotNull { node -> parseItem(node, category) }
    }

    private fun readItems(body: String): List<JsonNode>? {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        val list = root.path("result").path("data")
        return if (list.isArray) list.toList() else null
    }

    private fun parseItem(node: JsonNode, category: NewsCategory): MarketNews? {
        val title = node.path("title").asString("").trim()
        if (title.isEmpty()) {
            return null
        }
        val intro = node.path("intro").asString("").trim()
        val url = node.path("url").asString("").trim().ifEmpty { null }
        return MarketNews(
            id = identifierGenerator.nextId(),
            category = category,
            symbol = null,
            title = title,
            // Summary stays the raw single-line intro for a compact preview; the body is paragraphed
            // so the detail page does not render it as one unbroken wall of text.
            summary = intro,
            content = toParagraphs(intro),
            source = SOURCE_NAME,
            url = url,
            publishedAt = parsePublishedAt(node.path("ctime").asString("")),
        )
    }

    /**
     * Turns the Sina intro into a paragraphed body.
     *
     * The roll feed carries no markup and no line breaks: paragraphs are marked only by the run of
     * leading full-width spaces (U+3000) Chinese articles use for first-line indentation, so the whole
     * intro arrives as one unbroken run. Splitting on that indent run and rejoining with blank lines
     * yields Markdown paragraphs the detail page can render as separate blocks; intra-paragraph runs of
     * whitespace (half-width gaps the feed leaves between sentences) are collapsed so no odd gaps stay.
     */
    private fun toParagraphs(intro: String): String =
        intro
            .split(PARAGRAPH_INDENT)
            .map { it.replace(WHITESPACE, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    /**
     * Parses the Sina ctime epoch-seconds value, falling back to now when it is absent or malformed
     * so an item with a bad timestamp is still kept.
     */
    private fun parsePublishedAt(raw: String): Instant {
        val seconds = raw.trim().toLongOrNull() ?: return Instant.now()
        return runCatching {
            Instant.ofEpochSecond(seconds)
        }.getOrElse { Instant.now() }
    }

    companion object {
        const val SOURCE_NAME = "sina"

        /**
         * One or more full-width spaces (U+3000), the first-line indent that marks a paragraph break in
         * the otherwise unbroken Sina intro. A run is treated as a single break so a doubly-indented
         * paragraph does not yield an empty segment.
         */
        private val PARAGRAPH_INDENT = "\u3000+".toRegex()

        /**
         * Collapses intra-paragraph whitespace runs (half-width gaps between sentences) to one space.
         */
        private val WHITESPACE = "\\s+".toRegex()
    }
}
