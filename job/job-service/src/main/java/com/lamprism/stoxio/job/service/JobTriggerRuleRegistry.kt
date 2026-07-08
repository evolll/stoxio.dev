package com.lamprism.stoxio.job.service

import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventRoute
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerRule
import com.lamprism.stoxio.job.JobTriggerType
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * In-memory registry of trigger behavior.
 *
 * @author RollW
 */
@Component
class JobTriggerRuleRegistry(
    rules: List<JobTriggerRule>,
) {
    private val rulesByType: Map<JobTriggerType, JobTriggerRule>

    init {
        val indexed = linkedMapOf<JobTriggerType, JobTriggerRule>()
        rules.forEach { rule ->
            val previous = indexed.putIfAbsent(rule.type, rule)
            require(previous == null) { "Duplicate job trigger rule for ${rule.type}." }
        }
        rulesByType = indexed
    }

    fun firstFire(trigger: JobTrigger, from: Instant): Instant? {
        return rulesByType[trigger.type]?.firstFire(trigger, from)
    }

    fun nextFireAfter(trigger: JobTrigger, from: Instant): Instant? {
        return rulesByType[trigger.type]?.nextFireAfter(trigger, from)
    }

    fun eventRoute(trigger: JobTrigger): JobEventRoute? {
        return rulesByType[trigger.type]?.eventRoute(trigger)
    }

    fun matchesEvent(trigger: JobTrigger, event: JobEvent): Boolean {
        return rulesByType[trigger.type]?.matchesEvent(trigger, event) ?: false
    }
}
