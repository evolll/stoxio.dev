package com.lamprism.stoxio.portfolio.analysis.risk

/**
 * Bounded hypothetical risk impact of adding one candidate to a portfolio.
 *
 * @author RollW
 */
data class CandidateRiskImpact(
    val instrumentId: String,
    val status: CandidateRiskImpactStatus,
    val correlation: Double? = null,
    val annualizedVolatilityChange: Double? = null,
    val commonObservationCount: Int = 0,
)
