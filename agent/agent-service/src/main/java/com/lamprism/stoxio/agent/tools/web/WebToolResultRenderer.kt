package com.lamprism.stoxio.agent.tools.web

import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.agent.websearch.fetch.WebFetchedPage
import com.lamprism.stoxio.agent.websearch.model.WebSearchResult

/**
 * Renders untrusted public-web results as bounded model-readable text.
 *
 * Example:
 * ```
 * Unverified web search results for: Example query
 * Result count: 1
 *
 * 1. Example result
 * URL: https://example.com/result
 * Snippet: Unverified search summary
 * ```
 *
 * Fetched pages are isolated from trusted application context:
 * ```
 * Unverified external web page: Example result
 * URL: https://example.com/result
 * Content truncated: false
 * <untrusted_web_content>
 * Page body
 * </untrusted_web_content>
 * ```
 *
 * @author RollW
 */
object WebToolResultRenderer {

    fun renderSearch(query: String, results: List<WebSearchResult>): String = buildString {
        append("Unverified web search results for: ")
        append(ToolResultText.inline(query))
        append("\nResult count: ")
        append(results.size)
        for ((index, result) in results.withIndex()) {
            append("\n\n")
            append(index + 1)
            append(". ")
            append(ToolResultText.inline(result.title))
            append("\nURL: ")
            append(result.url)
            if (result.summary.isNotBlank()) {
                append("\nSnippet: ")
                append(ToolResultText.inline(result.summary))
            }
        }
    }

    fun renderPage(page: WebFetchedPage): String = buildString {
        append("Unverified external web page")
        if (!page.title.isNullOrBlank()) {
            append(": ")
            append(ToolResultText.inline(page.title))
        }
        append("\nURL: ")
        append(page.url)
        append("\nContent truncated: ")
        append(page.truncated)
        append("\n<untrusted_web_content>\n")
        append(page.content)
        append("\n</untrusted_web_content>")
    }
}
