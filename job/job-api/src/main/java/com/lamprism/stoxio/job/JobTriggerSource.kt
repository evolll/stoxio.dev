package com.lamprism.stoxio.job

/**
 * Runtime source that caused a candidate to fire.
 *
 * @author RollW
 */
enum class JobTriggerSource {
    TIME,
    EVENT,
    MANUAL,
    RECONCILE,
}
