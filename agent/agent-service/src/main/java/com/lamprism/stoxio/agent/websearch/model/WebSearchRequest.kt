package com.lamprism.stoxio.agent.websearch.model

data class WebSearchRequest(
    val query: String,
    val limit: Int,
    val freshness: WebSearchFreshness,
)
