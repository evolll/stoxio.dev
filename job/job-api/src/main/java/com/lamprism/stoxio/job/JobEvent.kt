package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Generic event ingress payload.
 *
 * @author RollW
 */
data class JobEvent(
    val type: String,
    val key: String?,
    val occurredAt: Instant,
    val payload: Any? = null,
)
