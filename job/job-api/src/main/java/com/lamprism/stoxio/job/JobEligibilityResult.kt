package com.lamprism.stoxio.job

/**
 * Eligibility decision for one candidate.
 *
 * @author RollW
 */
data class JobEligibilityResult(
    val eligible: Boolean,
    val error: JobError? = null,
) {
    companion object {
        fun allow(): JobEligibilityResult {
            return JobEligibilityResult(eligible = true)
        }

        fun reject(error: JobError): JobEligibilityResult {
            return JobEligibilityResult(eligible = false, error = error)
        }
    }
}
