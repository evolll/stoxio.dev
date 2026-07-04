package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import java.time.Duration
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Computes when a time-driven [TaskTrigger] should next fire. EVENT triggers have no schedule and
 * always return null (they are driven by the event bus, not the clock).
 *
 * Separated from the executor so the "when does this fire next" logic — cron parsing, interval math,
 * one-shot semantics — is testable in isolation and reused by both the executor (recompute after a
 * fire) and task creation (the initial [TaskTrigger]).
 *
 * @author RollW
 */
@Component
class TaskScheduleCalculator(
    rules: List<TaskTriggerScheduleRule>,
) {
    private val ruleByType = rules.associateBy { it.type }

    /**
     * The next fire instant strictly after [from] for [trigger], or null if the trigger does not fire
     * again (a ONCE task already past its instant, an EVENT trigger, or an unparseable cron).
     */
    fun nextFireAfter(trigger: TaskTrigger, from: Instant): Instant? =
        ruleFor(trigger).nextFireAfter(trigger, from)

    /**
     * The first fire instant for a freshly created [trigger], evaluated from [now]. For ONCE this is
     * the configured instant (even though it is "from now"); for INTERVAL/CRON it is the next slot.
     */
    fun firstFire(trigger: TaskTrigger, now: Instant): Instant? =
        ruleFor(trigger).firstFire(trigger, now)

    fun eventKey(trigger: TaskTrigger): String? =
        ruleFor(trigger).eventKey(trigger)

    fun defaultExpiry(trigger: TaskTrigger, now: Instant): Instant? =
        ruleFor(trigger).defaultExpiry(now)

    private fun ruleFor(trigger: TaskTrigger): TaskTriggerScheduleRule =
        ruleByType[trigger.type]
            ?: throw IllegalStateException("No schedule rule registered for ${trigger.type}.")

    companion object {
        /** A sensible default horizon for recurring tasks created without an explicit expiry. */
        val DEFAULT_RECURRING_HORIZON: Duration = Duration.ofDays(90)
    }
}
