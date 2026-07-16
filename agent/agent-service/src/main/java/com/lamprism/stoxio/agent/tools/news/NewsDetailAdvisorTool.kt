package com.lamprism.stoxio.agent.tools.news

import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.market.news.MarketNewsQuery
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import org.springframework.stereotype.Component

/**
 * Lets the agent read bounded slices of a single news article.
 *
 * @author RollW
 */
@Component
class NewsDetailAdvisorTool(
    private val marketNewsQuery: MarketNewsQuery,
) : HeadlessAdvisorTool {

    @Tool(
        name = "news_get_article",
        value = [
            "Read one bounded slice of a news article by id. Use an id returned by news_list_by_instrument, news_list_by_category, or news_search. The tool returns title, summary, metadata, content slice, offset, nextOffset, totalChars, and truncated. Start with offset 0 and a modest maxChars; if truncated is true and more body is needed, call again with nextOffset.",
        ],
    )
    fun getArticle(
        @P(name = "id", description = "News item id from a news list tool result") id: String,
        @P(
            name = "offset",
            description = "Zero-based character offset into the article body. Use 0 for the first slice.",
            defaultValue = "0",
        ) offset: Int,
        @P(
            name = "maxChars",
            description = "Maximum body characters to return in this call. Defaults to 2400 and is capped at 6000.",
            defaultValue = "2400",
        ) maxChars: Int,
    ): String {
        if (id.isBlank()) {
            return ToolResultText.failure("id is required and must not be blank.")
        }
        val news = marketNewsQuery.findById(id.trim())
            ?: return ToolResultText.unavailable("No news article found for id '$id'.")
        val safeOffset = offset.coerceIn(0, news.content.length)
        val safeLimit = maxChars.coerceIn(MIN_CONTENT_CHARS, MAX_CONTENT_CHARS)
        val end = (safeOffset + safeLimit).coerceAtMost(news.content.length)
        val nextOffset = if (end < news.content.length) end else null
        return NewsToolResultRenderer.renderArticle(
            NewsArticle(
                id = news.id,
                title = news.title,
                source = news.source,
                publishedAt = news.publishedAt.toString(),
                url = news.url,
                summary = news.summary,
                content = news.content.substring(safeOffset, end),
                offset = safeOffset,
                nextOffset = nextOffset,
                totalChars = news.content.length,
                truncated = nextOffset != null,
            ),
        )
    }

    companion object {
        private const val MIN_CONTENT_CHARS = 400
        private const val MAX_CONTENT_CHARS = 6000
    }
}
