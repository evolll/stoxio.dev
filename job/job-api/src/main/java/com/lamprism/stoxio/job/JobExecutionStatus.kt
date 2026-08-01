package com.lamprism.stoxio.job

/**
 * Durable execution runtime state.
 *
 * @author RollW
 */
enum class JobExecutionStatus {
    PENDING,
    RUNNING,
    RETRYING,
    SUCCEEDED,
    FAILED,
    SKIPPED,
}
