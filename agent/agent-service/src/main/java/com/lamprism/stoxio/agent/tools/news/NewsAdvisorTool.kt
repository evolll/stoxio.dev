package com.lamprism.stoxio.agent.tools.news

import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolCallResult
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

    @Tool("Recent news for one instrument by symbol. Returns each item's id, title, source and publish time (not the body). Use the id with the news detail tool to read the full article. n is capped at 15.")
    fun stockNews(
        @P(name = "symbol", description = "Instrument symbol, e.g. '600519' or 'AAPL'") symbol: String,
        @P(name = "n", description = "Number of news items to return, max 15") n: Int,
    ): ToolCallResult<List<NewsBrief>> {
        val limit = ToolArguments.coerceLimit(n, 15)
        val stored = marketNewsQuery.recentForSymbol(symbol, limit)
        val items = stored.ifEmpty {
            newsCollection.collectStock(symbol, limit)
        }
        return ToolCallResult.ok(items.map { it.toBrief() })
    }

    @Tool("Recent market news by category. Returns each item's id, title, source and publish time; use the id with the news detail tool for the full body. n is capped at 15.")
    fun categoryNews(
        @P(
            name = "category",
            description = "News category: GENERAL, STOCK, MARKET, ANNOUNCEMENT, RESEARCH, INTERNATIONAL, DOMESTIC, POLICY",
        ) category: String,
        @P(name = "n", description = "Number of news items to return, max 15") n: Int,
    ): ToolCallResult<List<NewsBrief>> {
        val limit = ToolArguments.coerceLimit(n, 15)
        val parsed = parseCategory(category)
            ?: return ToolCallResult.fail(unknownCategoryMessage(category))
        val stored = marketNewsQuery.recentByCategory(parsed, limit)
        val items = stored.ifEmpty {
            newsCollection.collectCategory(parsed, limit)
        }
        return ToolCallResult.ok(items.map { it.toBrief() })
    }

    @Tool("Search news by free-text keyword across all categories, store first then live fallback. Returns each item's id, title, source and publish time; use the id with the news detail tool for the full body. n is capped at 15.")
    fun searchNews(
        @P(name = "keyword", description = "Search keyword, e.g. 'AI', 'rate cut', stock name") keyword: String,
        @P(name = "n", description = "Number of news items to return, max 15") n: Int,
    ): ToolCallResult<List<NewsBrief>> {
        val limit = ToolArguments.coerceLimit(n, 15)
        val stored = marketNewsQuery.searchNews(keyword, limit)
        if (stored.size >= limit) {
            return ToolCallResult.ok(stored.map { it.toBrief() })
        }
        val upstream = newsCollection.collectStock(keyword, limit)
        val seenTitles = stored.map { it.title }.toMutableSet()
        val merged = stored.toMutableList()
        for (item in upstream) {
            if (merged.size >= limit) {
                break
            }
            if (seenTitles.add(item.title)) {
                merged.add(item)
            }
        }
        return ToolCallResult.ok(merged.map { it.toBrief() })
    }

    private fun parseCategory(category: String): NewsCategory? =
        runCatching {
            enumValueOf<NewsCategory>(category.trim().uppercase())
        }.getOrNull()

    private fun unknownCategoryMessage(category: String): String =
        "Unknown category '$category'. Valid values: ${NewsCategory.entries.joinToString(", ") { it.name }}."

    private fun MarketNews.toBrief(): NewsBrief = NewsBrief(id, title, source, publishedAt.toString())
}
