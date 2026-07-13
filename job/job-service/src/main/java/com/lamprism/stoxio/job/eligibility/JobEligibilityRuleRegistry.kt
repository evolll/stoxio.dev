package com.lamprism.stoxio.job.eligibility

import com.lamprism.stoxio.job.JobEligibilityRule
import org.springframework.stereotype.Component

/**
 * In-memory registry of eligibility rules.
 *
 * @author RollW
 */
@Component
class JobEligibilityRuleRegistry(
    rules: List<JobEligibilityRule>,
) {
    private val rulesByKey: Map<String, JobEligibilityRule>

    init {
        val indexed = linkedMapOf<String, JobEligibilityRule>()
        rules.forEach { rule ->
            require(rule.key.isNotBlank()) { "Eligibility rule key must not be blank." }
            val previous = indexed.putIfAbsent(rule.key, rule)
            require(previous == null) { "Duplicate eligibility rule key: ${rule.key}" }
        }
        rulesByKey = indexed
    }

    fun find(key: String): JobEligibilityRule? {
        return rulesByKey[key]
    }
}
