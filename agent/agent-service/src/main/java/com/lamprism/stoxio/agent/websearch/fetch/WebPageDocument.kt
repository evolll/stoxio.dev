package com.lamprism.stoxio.agent.websearch.fetch

/**
 * Complete readable content extracted from one fetched web page.
 *
 * @author RollW
 */
data class WebPageDocument(
    val url: String,
    val title: String?,
    val content: String,
)
