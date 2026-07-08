package com.lamprism.stoxio.job

/**
 * Durable execution runtime state.
 *
 * @author RollW
 */
enum class JobExecutionStatus {
    RUNNING,
    SUCCEEDED,
    FAILED,
    SKIPPED,
}
