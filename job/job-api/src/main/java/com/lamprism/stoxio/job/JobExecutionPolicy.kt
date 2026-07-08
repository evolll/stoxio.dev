package com.lamprism.stoxio.job

/**
 * Definition-owned execution policy applied by the engine before invoking a runner.
 *
 * @author RollW
 */
data class JobExecutionPolicy(
    val eligibility: JobEligibilityExpression? = null,
    val concurrencyPolicy: JobConcurrencyPolicy = JobConcurrencyPolicy.DISALLOW_CONCURRENT,
    val manualRunPolicy: JobManualRunPolicy = JobManualRunPolicy.RESPECT_ELIGIBILITY,
)
