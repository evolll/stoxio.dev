package com.lamprism.stoxio.agent.tools.news

import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolCallResult
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.MarketNewsQuery
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.market.news.NewsCollection
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class NewsAdvisorTool(
    private val marketNewsQuery: MarketNewsQuery,
    private val newsCollection: NewsCollection,
) : HeadlessAdvisorTool {

    @Tool(
        name = "news_list_by_instrument",
        value = [
            "List recent news for one instrument. Returns each item's id, title, source, and publish time, not the body. Use news_get_article with the id when article text is needed. n is capped at 15.",
        ],
    )
    fun listByInstrument(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'. A bare code such as '600519' or 'AAPL' is also accepted for backward compatibility.",
        ) instrumentId: String,
        @P(name = "n", description = "Number of news items to return, max 15") n: Int,
    ): ToolCallResult<List<NewsBrief>> {
        val limit = ToolArguments.coerceLimit(n, 15)
        val normalizedInstrumentId = instrumentId.trim()
        if (normalizedInstrumentId.isBlank()) {
            return ToolCallResult.fail("instrumentId is required and must not be blank.")
        }
        val stored = marketNewsQuery.recentForInstrument(
            normalizedInstrumentId,
            PageRequest(size = limit),
        ).content
        val items = stored.ifEmpty {
            newsCollection.collectInstrument(normalizedInstrumentId, limit)
        }
        return ToolCallResult.ok(items.map { it.toBrief() })
    }

    @Tool(
        name = "news_list_by_category",
        value = [
            "List recent market news by category. Returns each item's id, title, source, and publish time. Use news_get_article with the id when article text is needed. n is capped at 15.",
        ],
    )
    fun listByCategory(
        @P(
            name = "category",
            description = "News category: GENERAL, STOCK, MARKET, ANNOUNCEMENT, RESEARCH, INTERNATIONAL, DOMESTIC, POLICY",
        ) category: String,
        @P(name = "n", description = "Number of news items to return, max 15") n: Int,
    ): ToolCallResult<List<NewsBrief>> {
        val limit = ToolArguments.coerceLimit(n, 15)
        val parsed = parseCategory(category)
            ?: return ToolCallResult.fail(unknownCategoryMessage(category))
        val stored = marketNewsQuery.recentByCategory(parsed, PageRequest(size = limit)).content
        val items = stored.ifEmpty {
            newsCollection.collectCategory(parsed, limit)
        }
        return ToolCallResult.ok(items.map { it.toBrief() })
    }

    @Tool(
        name = "news_search",
        value = [
            "Search stored news by free-text keyword across all categories. Returns each item's id, title, source, and publish time. Use news_get_article with the id when article text is needed. n is capped at 15.",
        ],
    )
    fun search(
        @P(name = "keyword", description = "Search keyword, e.g. 'AI', 'rate cut', stock name") keyword: String,
        @P(name = "n", description = "Number of news items to return, max 15") n: Int,
    ): ToolCallResult<List<NewsBrief>> {
        val limit = ToolArguments.coerceLimit(n, 15)
        val stored = marketNewsQuery.searchNews(keyword, PageRequest(size = limit)).content
        return ToolCallResult.ok(stored.map { it.toBrief() })
    }

    private fun parseCategory(category: String): NewsCategory? =
        runCatching {
            enumValueOf<NewsCategory>(category.trim().uppercase())
        }.getOrNull()

    private fun unknownCategoryMessage(category: String): String =
        "Unknown category '$category'. Valid values: ${NewsCategory.entries.joinToString(", ") { it.name }}."

    private fun MarketNews.toBrief(): NewsBrief = NewsBrief(id, title, source, publishedAt.toString())
}
