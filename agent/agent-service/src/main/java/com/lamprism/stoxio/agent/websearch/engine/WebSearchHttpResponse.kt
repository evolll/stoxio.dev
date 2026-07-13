package com.lamprism.stoxio.agent.websearch.engine

data class WebSearchHttpResponse(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long?,
)
