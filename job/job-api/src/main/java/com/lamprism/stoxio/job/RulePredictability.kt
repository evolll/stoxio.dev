package com.lamprism.stoxio.job

/**
 * Whether an eligibility rule can be evaluated before runtime.
 *
 * @author RollW
 */
enum class RulePredictability {
    PREDICTABLE,
    RUNTIME_ONLY,
}
