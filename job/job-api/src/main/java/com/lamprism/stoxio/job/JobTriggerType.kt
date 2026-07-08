package com.lamprism.stoxio.job

/**
 * Candidate source type.
 *
 * @author RollW
 */
enum class JobTriggerType {
    ONCE,
    CRON,
    INTERVAL,
    EVENT,
}
