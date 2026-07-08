package com.lamprism.stoxio.job.service

import com.lamprism.stoxio.job.JobEventMatchContext
import com.lamprism.stoxio.job.JobEventMatcher
import com.lamprism.stoxio.job.JobEventMatcherRule
import org.springframework.stereotype.Component

/**
 * In-memory registry of event matcher rules.
 *
 * @author RollW
 */
@Component
class JobEventMatcherRegistry(
    rules: List<JobEventMatcherRule>,
) {
    private val rulesByKey: Map<String, JobEventMatcherRule>

    init {
        val indexed = linkedMapOf<String, JobEventMatcherRule>()
        rules.forEach { rule ->
            require(rule.key.isNotBlank()) { "Event matcher rule key must not be blank." }
            val previous = indexed.putIfAbsent(rule.key, rule)
            require(previous == null) { "Duplicate event matcher rule key: ${rule.key}" }
        }
        rulesByKey = indexed
    }

    fun matches(matcher: JobEventMatcher?, context: JobEventMatchContext): Boolean {
        if (matcher == null) {
            return true
        }
        val rule = rulesByKey[matcher.ruleKey] ?: return false
        return rule.matches(context, matcher.config)
    }
}
