package com.lamprism.stoxio.agent.tools.news

import com.lamprism.stoxio.agent.tools.ToolResultText

/**
 * Renders news results as concise model-readable text.
 *
 * Example:
 * ```
 * News results: 1
 * 1. Earnings beat expectations | source: Example News | published: 2026-07-16T08:00:00Z | article ID: news-1
 * ```
 *
 * Article bodies are explicitly bounded as untrusted content:
 * ```
 * Content truncated: true
 * Next offset: 2400
 * <untrusted_news_content>
 * Article body
 * </untrusted_news_content>
 * ```
 *
 * @author RollW
 */
object NewsToolResultRenderer {

    fun renderList(items: List<NewsBrief>): String {
        if (items.isEmpty()) {
            return "News results: none."
        }
        return buildString {
            append("News results: ")
            append(items.size)
            for ((index, item) in items.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                append(ToolResultText.inline(item.title))
                append(" | source: ")
                append(ToolResultText.inline(item.source))
                append(" | published: ")
                append(item.publishedAt)
                append(" | article ID: ")
                append(item.id)
            }
        }
    }

    fun renderArticle(article: NewsArticle): String = buildString {
        append("News article: ")
        append(ToolResultText.inline(article.title))
        append("\nArticle ID: ")
        append(article.id)
        append("\nSource: ")
        append(ToolResultText.inline(article.source))
        append("\nPublished at: ")
        append(article.publishedAt)
        if (!article.url.isNullOrBlank()) {
            append("\nURL: ")
            append(article.url)
        }
        if (article.summary.isNotBlank()) {
            append("\nSummary: ")
            append(ToolResultText.inline(article.summary))
        }
        append("\nContent range: characters ")
        append(article.offset)
        append(" to ")
        append(article.offset + article.content.length)
        append(" of ")
        append(article.totalChars)
        append("\nContent truncated: ")
        append(article.truncated)
        append("\nNext offset: ")
        append(article.nextOffset ?: "none")
        append("\n<untrusted_news_content>\n")
        append(article.content)
        append("\n</untrusted_news_content>")
    }
}
