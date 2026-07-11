package com.lamprism.stoxio.agent.schedule

/**
 * A numeric predicate over one published instrument metric.
 *
 * @author RollW
 */
data class TaskEventCondition(
    val metric: TaskEventMetric,
    val comparator: TaskComparator,
    val threshold: Double,
)
