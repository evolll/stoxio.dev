package com.lamprism.stoxio.market.performance

/**
 * Complete input required for deterministic performance analysis.
 *
 * @author RollW
 */
data class PerformanceAnalysisInput(
    val returns: List<PerformanceObservation>,
    val benchmarkReturns: List<PerformanceObservation> = emptyList(),
    val riskFreeReturns: List<PerformanceObservation> = emptyList(),
    val riskFreeRateStatus: RiskFreeRateStatus = RiskFreeRateStatus.UNAVAILABLE,
    val annualizationFactor: Int = 252,
    val minimumAcceptableReturn: Double = 0.0,
) {
    init {
        require(annualizationFactor > 0) {
            "Annualization factor must be positive."
        }
        require(minimumAcceptableReturn.isFinite()) {
            "Minimum acceptable return must be finite."
        }
    }
}
