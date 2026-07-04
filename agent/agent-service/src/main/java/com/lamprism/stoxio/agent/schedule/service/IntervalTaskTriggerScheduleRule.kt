package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Fixed interval trigger scheduling.
 *
 * @author RollW
 */
@Component
class IntervalTaskTriggerScheduleRule : TaskTriggerScheduleRule {
    override val type: TaskTriggerType = TaskTriggerType.INTERVAL

    override fun nextFireAfter(trigger: TaskTrigger, from: Instant): Instant? =
        trigger.intervalSeconds
            ?.takeIf { it > 0 }
            ?.let { from.plusSeconds(it) }

    override fun defaultExpiry(now: Instant): Instant =
        now.plus(TaskScheduleCalculator.DEFAULT_RECURRING_HORIZON)
}
