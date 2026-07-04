package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import java.time.Instant

/**
 * Scheduling behavior for one task trigger variant.
 *
 * @author RollW
 */
interface TaskTriggerScheduleRule {
    val type: TaskTriggerType

    fun nextFireAfter(trigger: TaskTrigger, from: Instant): Instant?

    fun firstFire(trigger: TaskTrigger, now: Instant): Instant? = nextFireAfter(trigger, now)

    fun eventKey(trigger: TaskTrigger): String? = null

    fun defaultExpiry(now: Instant): Instant? = null
}
