package com.lamprism.stoxio.agent.websearch.fetch

import java.time.Duration

class WebFetchException(
    val kind: WebFetchFailureKind,
    message: String,
    val statusCode: Int? = null,
    val retryAfter: Duration? = null,
    val challengeVendor: String? = null,
) : RuntimeException(message)
