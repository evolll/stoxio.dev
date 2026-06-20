package com.lamprism.stoxio.agent.schedule

/**
 * What makes a [ScheduledAgentTask] fire.
 *
 * - [ONCE]: fires a single time at a fixed instant, then archives.
 * - [CRON]: fires on a cron schedule (Spring cron expression).
 * - [INTERVAL]: fires every fixed interval.
 * - [EVENT]: fires when a domain event matches a cheap predicate (e.g. a quote update crossing a
 *   price threshold). No timer; driven by the event bus, not the clock.
 *
 * @author RollW
 */
enum class TaskTriggerType {
    ONCE,
    CRON,
    INTERVAL,
    EVENT,
}
