package com.lamprism.stoxio.market.performance

/**
 * A numeric performance value together with its explicit availability state.
 *
 * @author RollW
 */
data class PerformanceMetric(
    val value: Double? = null,
    val status: PerformanceMetricStatus = PerformanceMetricStatus.INSUFFICIENT_DATA,
)
