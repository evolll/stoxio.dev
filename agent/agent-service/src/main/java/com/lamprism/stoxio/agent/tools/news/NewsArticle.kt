package com.lamprism.stoxio.agent.tools.news

/**
 * One bounded article body slice returned to the LLM.
 *
 * @author RollW
 */
data class NewsArticle(
    val id: String,
    val title: String,
    val source: String,
    val publishedAt: String,
    val url: String?,
    val summary: String,
    val content: String,
    val offset: Int,
    val nextOffset: Int?,
    val totalChars: Int,
    val truncated: Boolean,
)
