package com.lamprism.stoxio.agent.websearch.fetch

data class WebFetchedPage(
    val url: String,
    val title: String?,
    val content: String,
    val truncated: Boolean,
)
