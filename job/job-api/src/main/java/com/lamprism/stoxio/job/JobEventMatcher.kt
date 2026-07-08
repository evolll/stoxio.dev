package com.lamprism.stoxio.job

/**
 * Optional trigger-owned event predicate.
 *
 * @author RollW
 */
data class JobEventMatcher(
    val ruleKey: String,
    val config: JobRuleConfig = JobRuleConfig(),
)
