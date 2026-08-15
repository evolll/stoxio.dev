package com.lamprism.stoxio.agent.tools.web

import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.agent.websearch.fetch.WebFetchException
import com.lamprism.stoxio.agent.websearch.fetch.WebFetchFailureKind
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
 * Content range: characters 0 to 4000 of 9200
 * Content truncated: true
 * Next offset: 4000
 * <untrusted_web_content>
 * Page body
 * </untrusted_web_content>
 * ```
 *
 * Access restrictions are rendered with a semantic reason and recovery action:
 * ```
 * Web page fetch unavailable.
 * Reason: Website access restricted [ACCESS_RESTRICTED]
 * HTTP status: 412
 * Suggested action: Do not retry this URL immediately. Use another public source if the missing information matters.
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
        append("\nContent range: characters ")
        append(page.offset)
        append(" to ")
        append(page.offset + page.content.length)
        append(" of ")
        append(page.totalChars)
        append("\nContent truncated: ")
        append(page.truncated)
        append("\nNext offset: ")
        append(page.nextOffset ?: "none")
        append("\n<untrusted_web_content>\n")
        append(page.content)
        append("\n</untrusted_web_content>")
    }

    fun renderFetchFailure(cause: WebFetchException): String = buildString {
        append("Web page fetch unavailable.")
        append("\nReason: ")
        append(failureReason(cause.kind))
        cause.statusCode?.let { statusCode ->
            append("\nHTTP status: ")
            append(statusCode)
        }
        if (!cause.message.isNullOrBlank()) {
            append("\nDetail: ")
            append(ToolResultText.inline(cause.message))
        }
        append("\nSuggested action: ")
        append(recoveryAction(cause.kind))
    }

    private fun failureReason(kind: WebFetchFailureKind): String {
        val description = when (kind) {
            WebFetchFailureKind.INVALID_URL -> "Invalid or disallowed URL"
            WebFetchFailureKind.SOURCE_COOLDOWN -> "Website temporarily in cooldown"
            WebFetchFailureKind.TIMEOUT -> "Website request timed out"
            WebFetchFailureKind.INTERRUPTED -> "Website request interrupted"
            WebFetchFailureKind.ACCESS_RESTRICTED -> "Website access restricted"
            WebFetchFailureKind.RATE_LIMITED -> "Website request rate limited"
            WebFetchFailureKind.AUTHENTICATION_REQUIRED -> "Website authentication required"
            WebFetchFailureKind.HTTP_ERROR -> "Website returned an HTTP error"
            WebFetchFailureKind.SERVER_ERROR -> "Website server unavailable"
            WebFetchFailureKind.BOT_CHALLENGE -> "Website bot challenge detected"
            WebFetchFailureKind.REDIRECT_LIMIT -> "Website redirect limit exceeded"
            WebFetchFailureKind.DISALLOWED_REDIRECT -> "Website redirected to a disallowed URL"
            WebFetchFailureKind.UNSUPPORTED_CONTENT -> "Unsupported website content type"
            WebFetchFailureKind.CONTENT_TOO_LARGE -> "Website response too large"
            WebFetchFailureKind.NO_READABLE_CONTENT -> "No readable website content"
            WebFetchFailureKind.FETCH_FAILED -> "Website request failed"
        }
        return ToolResultText.semanticCode(description, kind.name)
    }

    private fun recoveryAction(kind: WebFetchFailureKind): String = when (kind) {
        WebFetchFailureKind.INVALID_URL,
        WebFetchFailureKind.DISALLOWED_REDIRECT,
            -> "Check the URL and use only a public HTTP or HTTPS address."

        WebFetchFailureKind.ACCESS_RESTRICTED,
        WebFetchFailureKind.SOURCE_COOLDOWN,
        WebFetchFailureKind.BOT_CHALLENGE,
            -> "Do not retry this URL immediately. Use another public source if the missing information matters."

        WebFetchFailureKind.RATE_LIMITED ->
            "Do not retry this URL immediately. Use another public source or try again later."

        WebFetchFailureKind.AUTHENTICATION_REQUIRED ->
            "Use a public source that does not require authentication."

        WebFetchFailureKind.NO_READABLE_CONTENT ->
            "Use another public source because this page may require client-side rendering."

        WebFetchFailureKind.INTERRUPTED -> "Retry only if the original request is still active."
        else -> "Use another public source if the missing information matters."
    }
}
