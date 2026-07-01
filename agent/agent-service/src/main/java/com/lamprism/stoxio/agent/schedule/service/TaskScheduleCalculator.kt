package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.springframework.scheduling.support.CronExpression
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
class TaskScheduleCalculator {

    /**
     * The next fire instant strictly after [from] for [trigger], or null if the trigger does not fire
     * again (a ONCE task already past its instant, an EVENT trigger, or an unparseable cron).
     */
    fun nextFireAfter(trigger: TaskTrigger, from: Instant): Instant? = when (trigger.type) {
        TaskTriggerType.ONCE -> trigger.fireAt?.takeIf { it.isAfter(from) }
        TaskTriggerType.INTERVAL -> trigger.intervalSeconds
            ?.takeIf { it > 0 }
            ?.let { from.plusSeconds(it) }

        TaskTriggerType.CRON -> nextCron(trigger, from)
        TaskTriggerType.EVENT -> null
    }

    /**
     * The first fire instant for a freshly created [trigger], evaluated from [now]. For ONCE this is
     * the configured instant (even though it is "from now"); for INTERVAL/CRON it is the next slot.
     */
    fun firstFire(trigger: TaskTrigger, now: Instant): Instant? = when (trigger.type) {
        TaskTriggerType.ONCE -> trigger.fireAt
        else -> nextFireAfter(trigger, now)
    }

    private fun nextCron(trigger: TaskTrigger, from: Instant): Instant? {
        val expression = trigger.cron ?: return null
        if (!CronExpression.isValidExpression(expression)) {
            return null
        }
        val zone = trigger.zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: DEFAULT_CRON_ZONE
        val current = ZonedDateTime.ofInstant(from, zone)
        return CronExpression.parse(expression).next(current)?.toInstant()
    }

    companion object {
        /** A sensible default horizon for recurring tasks created without an explicit expiry. */
        val DEFAULT_RECURRING_HORIZON: Duration = Duration.ofDays(90)
        private val DEFAULT_CRON_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")
    }
}
