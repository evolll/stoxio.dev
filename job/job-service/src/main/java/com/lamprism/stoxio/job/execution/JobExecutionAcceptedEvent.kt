package com.lamprism.stoxio.job.execution

/**
 * Wakes the asynchronous executor after a job execution intent has been persisted.
 *
 * @author RollW
 */
data class JobExecutionAcceptedEvent(
    val executionId: String,
)
