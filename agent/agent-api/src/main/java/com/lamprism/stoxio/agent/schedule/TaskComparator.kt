package com.lamprism.stoxio.agent.schedule

/**
 * Comparison used by a price-cross [TaskTrigger]: the predicate fires when the instrument's latest
 * price relates to the threshold this way.
 *
 * @author RollW
 */
enum class TaskComparator {
    /** Latest price is at or above the threshold. */
    GTE,

    /** Latest price is at or below the threshold. */
    LTE,
    ;

    fun matches(price: Double, threshold: Double): Boolean = when (this) {
        GTE -> price >= threshold
        LTE -> price <= threshold
    }
}
