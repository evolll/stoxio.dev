package com.lamprism.stoxio.job.trigger

import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventRoute
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerRule
import com.lamprism.stoxio.job.JobTriggerType
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Trigger rule for one-shot schedules.
 *
 * @author RollW
 */
@Component
class OnceJobTriggerRule : JobTriggerRule {
    override val type: JobTriggerType = JobTriggerType.ONCE

    override fun firstFire(trigger: JobTrigger, from: Instant): Instant? {
        return trigger.fireAt
    }

    override fun nextFireAfter(trigger: JobTrigger, from: Instant): Instant? {
        return null
    }

    override fun eventRoute(trigger: JobTrigger): JobEventRoute? {
        return null
    }

    override fun matchesEvent(trigger: JobTrigger, event: JobEvent): Boolean {
        return false
    }
}
