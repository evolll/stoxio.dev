package com.lamprism.stoxio.agent.websearch

data class WebSearchHttpResponse(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long?,
)
