package com.lamprism.stoxio.job

/**
 * Indexed event route extracted from an event trigger.
 *
 * @author RollW
 */
data class JobEventRoute(
    val eventType: String,
    val eventKey: String?,
)
