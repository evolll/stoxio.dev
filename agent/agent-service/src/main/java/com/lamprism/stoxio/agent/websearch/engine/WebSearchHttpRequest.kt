package com.lamprism.stoxio.agent.websearch.engine

import org.springframework.http.HttpMethod
import java.net.URI

data class WebSearchHttpRequest(
    val method: HttpMethod,
    val uri: URI,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
)
