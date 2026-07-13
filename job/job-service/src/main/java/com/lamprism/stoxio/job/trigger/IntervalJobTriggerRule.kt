package com.lamprism.stoxio.job.trigger

import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventRoute
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerRule
import com.lamprism.stoxio.job.JobTriggerType
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Trigger rule for fixed interval schedules.
 *
 * @author RollW
 */
@Component
class IntervalJobTriggerRule : JobTriggerRule {
    override val type: JobTriggerType = JobTriggerType.INTERVAL

    override fun firstFire(trigger: JobTrigger, from: Instant): Instant? {
        return trigger.fireAt ?: nextFireAfter(trigger, from)
    }

    override fun nextFireAfter(trigger: JobTrigger, from: Instant): Instant? {
        val seconds = trigger.intervalSeconds ?: return null
        if (seconds <= 0) {
            return null
        }
        return from.plusSeconds(seconds)
    }

    override fun eventRoute(trigger: JobTrigger): JobEventRoute? {
        return null
    }

    override fun matchesEvent(trigger: JobTrigger, event: JobEvent): Boolean {
        return false
    }
}
