package com.lamprism.stoxio.market.performance

/**
 * Availability state for one calculated performance metric.
 *
 * @author RollW
 */
enum class PerformanceMetricStatus {
    AVAILABLE,
    INSUFFICIENT_DATA,
    ZERO_VARIANCE,
    MISSING_BENCHMARK,
    MISSING_RISK_FREE_RATE,
    INVALID_INPUT,
    NOT_APPLICABLE,
}
