package com.lamprism.stoxio.agent.tools.news

import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolCallResult
import com.lamprism.stoxio.market.news.MarketNewsQuery
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import org.springframework.stereotype.Component

/**
 * Lets the agent read the full body of a single news article. The list tools (stockNews,
 * categoryNews, searchNews) return only headlines to keep token usage low; once the model picks an
 * item worth reading, it fetches the full Markdown body here by the item's id.
 *
 * @author RollW
 */
@Component
class NewsDetailAdvisorTool(
    private val marketNewsQuery: MarketNewsQuery,
) : HeadlessAdvisorTool {

    @Tool(
        "Full body of one news article by its id. Use the id from a news list tool (stockNews, " +
                "categoryNews, searchNews). Returns the complete article text as Markdown plus its " +
                "title, source, publish time and link. Call this only when the body is needed; the list " +
                "tools already give headlines.",
    )
    fun newsArticle(
        @P(name = "id", description = "News item id from a news list tool result") id: String,
    ): ToolCallResult<NewsArticle> {
        if (id.isBlank()) {
            return ToolCallResult.fail("id is required and must not be blank.")
        }
        val news = marketNewsQuery.findById(id.trim())
            ?: return ToolCallResult.fail("No news article found for id '$id'.")
        return ToolCallResult.ok(
            NewsArticle(
                id = news.id,
                title = news.title,
                source = news.source,
                publishedAt = news.publishedAt.toString(),
                url = news.url,
                content = news.content,
            ),
        )
    }
}
