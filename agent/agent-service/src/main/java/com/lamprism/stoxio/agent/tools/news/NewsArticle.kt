package com.lamprism.stoxio.agent.tools.news

/**
 * Full news article returned to the LLM when it needs the body text, not just a headline. Kept
 * separate from [NewsBrief] (which omits the body to save tokens) so the model only pays for the
 * full content when it explicitly asks for one article.
 *
 * @param id the stable identifier of the stored item
 * @param title the headline
 * @param source the upstream source name
 * @param publishedAt the publish time rendered as text
 * @param url the canonical link to the original article, or null when none is available
 * @param content the full article body as Markdown
 *
 * @author RollW
 */
data class NewsArticle(
    val id: String,
    val title: String,
    val source: String,
    val publishedAt: String,
    val url: String?,
    val content: String,
)
