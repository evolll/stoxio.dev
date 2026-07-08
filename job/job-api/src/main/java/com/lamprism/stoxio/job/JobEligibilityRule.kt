package com.lamprism.stoxio.job

/**
 * Pluggable policy rule used by definition-owned eligibility expressions.
 *
 * @author RollW
 */
interface JobEligibilityRule {
    val key: String

    val predictability: RulePredictability

    fun evaluate(context: JobEligibilityContext, config: JobRuleConfig): JobEligibilityResult
}
