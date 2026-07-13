package com.lamprism.stoxio.agent.websearch.engine

import com.lamprism.stoxio.agent.websearch.model.WebSearchRequest
import java.time.Duration

interface WebSearchEngine {
    val id: String

    val minimumRequestInterval: Duration
        get() = DEFAULT_MINIMUM_REQUEST_INTERVAL

    val qualityWeight: Int
        get() = DEFAULT_QUALITY_WEIGHT

    fun supports(request: WebSearchRequest): Boolean = true

    fun createRequest(request: WebSearchRequest): WebSearchHttpRequest

    fun parse(response: WebSearchHttpResponse): List<WebSearchEngineResult>

    companion object {
        val DEFAULT_MINIMUM_REQUEST_INTERVAL: Duration = Duration.ofSeconds(1)
        const val DEFAULT_QUALITY_WEIGHT = 50
    }
}
