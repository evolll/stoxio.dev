package com.lamprism.stoxio.agent.websearch

data class WebFetchedPage(
    val url: String,
    val title: String?,
    val content: String,
    val truncated: Boolean,
)
