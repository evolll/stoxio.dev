package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * One-shot trigger scheduling.
 *
 * @author RollW
 */
@Component
class OnceTaskTriggerScheduleRule : TaskTriggerScheduleRule {
    override val type: TaskTriggerType = TaskTriggerType.ONCE

    override fun nextFireAfter(trigger: TaskTrigger, from: Instant): Instant? =
        trigger.fireAt?.takeIf { it.isAfter(from) }

    override fun firstFire(trigger: TaskTrigger, now: Instant): Instant? = trigger.fireAt
}
