package com.lamprism.stoxio.job

/**
 * Pluggable event predicate used by event triggers.
 *
 * @author RollW
 */
interface JobEventMatcherRule {
    val key: String

    fun matches(context: JobEventMatchContext, config: JobRuleConfig): Boolean
}
