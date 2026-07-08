package com.lamprism.stoxio.job

/**
 * Entry point for business modules to publish generic job events.
 *
 * @author RollW
 */
interface JobEventGateway {
    fun publish(event: JobEvent)
}
