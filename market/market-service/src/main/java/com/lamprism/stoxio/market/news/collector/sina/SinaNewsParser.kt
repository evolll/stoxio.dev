package com.lamprism.stoxio.market.news.collector.sina

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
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
            summary = intro,
            content = intro,
            source = SOURCE_NAME,
            url = url,
            publishedAt = parsePublishedAt(node.path("ctime").asString("")),
        )
    }

    /**
     * Parses the Sina ctime epoch-seconds value, falling back to now when it is absent or malformed
     * so an item with a bad timestamp is still kept.
     */
    private fun parsePublishedAt(raw: String): OffsetDateTime {
        val seconds = raw.trim().toLongOrNull() ?: return OffsetDateTime.now()
        return runCatching {
            OffsetDateTime.ofInstant(Instant.ofEpochSecond(seconds), ZoneOffset.UTC)
        }.getOrElse { OffsetDateTime.now() }
    }

    companion object {
        const val SOURCE_NAME = "sina"
    }
}
