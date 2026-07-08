package com.lamprism.stoxio.job.service

import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventMatchContext
import com.lamprism.stoxio.job.JobEventRoute
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerRule
import com.lamprism.stoxio.job.JobTriggerType
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Trigger rule for event-driven schedules.
 *
 * @author RollW
 */
@Component
class EventJobTriggerRule(
    private val matcherRegistry: JobEventMatcherRegistry,
) : JobTriggerRule {
    override val type: JobTriggerType = JobTriggerType.EVENT

    override fun firstFire(trigger: JobTrigger, from: Instant): Instant? {
        return null
    }

    override fun nextFireAfter(trigger: JobTrigger, from: Instant): Instant? {
        return null
    }

    override fun eventRoute(trigger: JobTrigger): JobEventRoute? {
        val eventType = trigger.eventType ?: return null
        return JobEventRoute(eventType = eventType, eventKey = trigger.eventKey)
    }

    override fun matchesEvent(trigger: JobTrigger, event: JobEvent): Boolean {
        val route = eventRoute(trigger) ?: return false
        if (route.eventType != event.type) {
            return false
        }
        if (route.eventKey != null && route.eventKey != event.key) {
            return false
        }
        return matcherRegistry.matches(trigger.matcher, JobEventMatchContext(trigger = trigger, event = event))
    }
}
