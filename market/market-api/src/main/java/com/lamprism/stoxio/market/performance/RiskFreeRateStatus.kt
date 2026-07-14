package com.lamprism.stoxio.market.performance

/**
 * Provenance state for risk-free returns used in performance analysis.
 *
 * @author RollW
 */
enum class RiskFreeRateStatus {
    PROVIDED,
    ASSUMED_ZERO,
    UNAVAILABLE,
}
