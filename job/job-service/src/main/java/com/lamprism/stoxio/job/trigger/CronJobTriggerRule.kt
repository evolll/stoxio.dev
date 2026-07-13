package com.lamprism.stoxio.job.trigger

import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventRoute
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerRule
import com.lamprism.stoxio.job.JobTriggerType
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.springframework.scheduling.support.CronExpression
import org.springframework.stereotype.Component

/**
 * Trigger rule for Spring cron expressions.
 *
 * @author RollW
 */
@Component
class CronJobTriggerRule : JobTriggerRule {
    override val type: JobTriggerType = JobTriggerType.CRON

    override fun firstFire(trigger: JobTrigger, from: Instant): Instant? {
        return nextFireAfter(trigger, from)
    }

    override fun nextFireAfter(trigger: JobTrigger, from: Instant): Instant? {
        val cron = trigger.cron ?: return null
        return runCatching {
            val zone = ZoneId.of(trigger.zone ?: "UTC")
            val base = ZonedDateTime.ofInstant(from, zone)
            CronExpression.parse(cron).next(base)?.toInstant()
        }.getOrNull()
    }

    override fun eventRoute(trigger: JobTrigger): JobEventRoute? {
        return null
    }

    override fun matchesEvent(trigger: JobTrigger, event: JobEvent): Boolean {
        return false
    }
}
