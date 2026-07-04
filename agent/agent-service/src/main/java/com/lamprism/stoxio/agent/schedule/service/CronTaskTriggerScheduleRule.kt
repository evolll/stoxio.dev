package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.springframework.scheduling.support.CronExpression
import org.springframework.stereotype.Component

/**
 * Cron trigger scheduling.
 *
 * @author RollW
 */
@Component
class CronTaskTriggerScheduleRule : TaskTriggerScheduleRule {
    override val type: TaskTriggerType = TaskTriggerType.CRON

    override fun nextFireAfter(trigger: TaskTrigger, from: Instant): Instant? {
        val expression = trigger.cron ?: return null
        if (!CronExpression.isValidExpression(expression)) {
            return null
        }
        val zone = trigger.zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: DEFAULT_CRON_ZONE
        val current = ZonedDateTime.ofInstant(from, zone)
        return CronExpression.parse(expression).next(current)?.toInstant()
    }

    override fun defaultExpiry(now: Instant): Instant =
        now.plus(TaskScheduleCalculator.DEFAULT_RECURRING_HORIZON)

    companion object {
        private val DEFAULT_CRON_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")
    }
}
