package com.lamprism.stoxio.job

/**
 * Context passed to event matcher rules.
 *
 * @author RollW
 */
data class JobEventMatchContext(
    val trigger: JobTrigger,
    val event: JobEvent,
)
