package com.lamprism.stoxio.portfolio.analysis.risk

/**
 * Availability of one candidate's marginal portfolio risk estimate.
 *
 * @author RollW
 */
enum class CandidateRiskImpactStatus {
    AVAILABLE,
    INSUFFICIENT_HISTORY,
    UNAVAILABLE,
}
