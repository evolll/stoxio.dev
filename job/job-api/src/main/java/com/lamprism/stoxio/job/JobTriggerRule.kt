package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Pluggable trigger behavior for one trigger type.
 *
 * @author RollW
 */
interface JobTriggerRule {
    val type: JobTriggerType

    fun firstFire(trigger: JobTrigger, from: Instant): Instant?

    fun nextFireAfter(trigger: JobTrigger, from: Instant): Instant?

    fun eventRoute(trigger: JobTrigger): JobEventRoute?

    fun matchesEvent(trigger: JobTrigger, event: JobEvent): Boolean
}
