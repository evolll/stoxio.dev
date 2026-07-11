package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Event trigger routing.
 *
 * @author RollW
 */
@Component
class EventTaskTriggerScheduleRule : TaskTriggerScheduleRule {
    override val type: TaskTriggerType = TaskTriggerType.EVENT

    override fun nextFireAfter(trigger: TaskTrigger, from: Instant): Instant? = null

    override fun eventKey(trigger: TaskTrigger): String? = trigger.eventKey ?: trigger.instrumentId
}
