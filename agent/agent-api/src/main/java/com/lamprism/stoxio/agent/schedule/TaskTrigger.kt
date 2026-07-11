package com.lamprism.stoxio.agent.schedule

import com.fasterxml.jackson.annotation.JsonInclude
import java.time.Instant

/**
 * The firing rule of a [ScheduledAgentTask], stored as one JSON object on the task row. It uses a
 * compact [type] discriminator plus the fields needed by that variant.
 *
 * Which fields are meaningful depends on [type]:
 * - [TaskTriggerType.ONCE]: [fireAt].
 * - [TaskTriggerType.CRON]: [cron] (evaluated in [zone]).
 * - [TaskTriggerType.INTERVAL]: [intervalSeconds].
 * - [TaskTriggerType.EVENT]: [eventKey] and [eventCondition] checked against the matching event.
 *   [instrumentId] remains the event key for instrument tasks persisted before generic event keys.
 *   The older [eventType], [comparator], and [threshold] fields remain readable for persisted price
 *   threshold tasks created before typed event conditions were introduced.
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
    val eventKey: String? = null,
    val eventCondition: TaskEventCondition? = null,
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

        fun instrumentMetric(
            instrumentId: String,
            eventCondition: TaskEventCondition,
        ): TaskTrigger = TaskTrigger(
            type = TaskTriggerType.EVENT,
            eventType = eventCondition.metric.eventType,
            instrumentId = instrumentId,
            eventCondition = eventCondition,
        )

        fun portfolioMetric(
            userId: Long,
            eventCondition: TaskEventCondition,
        ): TaskTrigger = TaskTrigger(
            type = TaskTriggerType.EVENT,
            eventType = eventCondition.metric.eventType,
            eventKey = userId.toString(),
            eventCondition = eventCondition,
        )

        const val EVENT_QUOTE_UPDATED: String = "QUOTE_UPDATED"
        const val EVENT_INSTRUMENT_METRIC_UPDATED: String = "INSTRUMENT_METRIC_UPDATED"
        const val EVENT_PORTFOLIO_RISK_UPDATED: String = "PORTFOLIO_RISK_UPDATED"
    }
}
