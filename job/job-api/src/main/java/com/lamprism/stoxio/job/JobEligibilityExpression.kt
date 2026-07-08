package com.lamprism.stoxio.job

/**
 * Definition-owned eligibility expression. The expression is code-owned and not persisted.
 *
 * @author RollW
 */
data class JobEligibilityExpression(
    val operator: JobEligibilityOperator,
    val ruleKey: String? = null,
    val config: JobRuleConfig = JobRuleConfig(),
    val children: List<JobEligibilityExpression> = emptyList(),
)
