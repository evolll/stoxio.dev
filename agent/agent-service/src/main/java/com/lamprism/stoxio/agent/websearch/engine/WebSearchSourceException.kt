package com.lamprism.stoxio.agent.websearch.engine

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

class WebSearchSourceException(
    val failureKind: SourceFailureKind,
    message: String,
    val retryAfter: Duration? = null,
) : RuntimeException(message)
