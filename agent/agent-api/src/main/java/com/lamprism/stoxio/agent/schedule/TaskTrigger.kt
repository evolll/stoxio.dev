package com.lamprism.stoxio.agent.schedule

import com.fasterxml.jackson.annotation.JsonInclude
import java.time.Instant

/**
 * The firing rule of a [ScheduledAgentTask], stored as one JSON object on the task row. Follows the
 * flat-shape convention used elsewhere (see ContentBlock): a [type] discriminator plus the nullable
 * fields the variant uses, rather than Jackson polymorphic subtyping, so the JSON stays stable and
 * trivially hand-editable.
 *
 * Which fields are meaningful depends on [type]:
 * - [TaskTriggerType.ONCE]: [fireAt].
 * - [TaskTriggerType.CRON]: [cron] (a Spring cron expression, evaluated in [zone]).
 * - [TaskTriggerType.INTERVAL]: [intervalSeconds].
 * - [TaskTriggerType.EVENT]: [eventType] plus the predicate fields ([instrumentId], [comparator],
 *   [threshold]) checked against the matching event.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class TaskTrigger(
    val type: TaskTriggerType,
    // ONCE
    val fireAt: Instant? = null,
    // CRON
    val cron: String? = null,
    val zone: String? = null,
    // INTERVAL
    val intervalSeconds: Long? = null,
    // EVENT
    val eventType: String? = null,
    val instrumentId: String? = null,
    val comparator: TaskComparator? = null,
    val threshold: Double? = null,
) {

    companion object {

        fun once(fireAt: Instant): TaskTrigger =
            TaskTrigger(type = TaskTriggerType.ONCE, fireAt = fireAt)

        fun cron(cron: String, zone: String? = null): TaskTrigger =
            TaskTrigger(type = TaskTriggerType.CRON, cron = cron, zone = zone)

        fun interval(intervalSeconds: Long): TaskTrigger =
            TaskTrigger(type = TaskTriggerType.INTERVAL, intervalSeconds = intervalSeconds)

        fun priceCross(
            instrumentId: String,
            comparator: TaskComparator,
            threshold: Double,
        ): TaskTrigger = TaskTrigger(
            type = TaskTriggerType.EVENT,
            eventType = EVENT_QUOTE_UPDATED,
            instrumentId = instrumentId,
            comparator = comparator,
            threshold = threshold,
        )

        /** The only event source wired in the first version: a refreshed quote for an instrument. */
        const val EVENT_QUOTE_UPDATED: String = "QUOTE_UPDATED"
    }
}
