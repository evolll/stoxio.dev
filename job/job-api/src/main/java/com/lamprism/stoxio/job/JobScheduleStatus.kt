package com.lamprism.stoxio.job

/**
 * Durable schedule runtime state.
 *
 * @author RollW
 */
enum class JobScheduleStatus {
    PENDING,
    RUNNING,
    DONE,
    FAILED,
}
