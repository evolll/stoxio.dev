package com.lamprism.stoxio.agent.websearch

data class WebSearchRequest(
    val query: String,
    val limit: Int,
    val freshness: WebSearchFreshness,
)
