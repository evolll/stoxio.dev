package com.lamprism.stoxio.recommendation

import com.lamprism.stoxio.market.performance.PerformanceMetricStatus

/**
 * Auditable value and score contribution for one model factor.
 *
 * @author RollW
 */
data class RecommendationFactorSnapshot(
    val name: String = "",
    val rawValue: Double? = null,
    val normalizedScore: Double? = null,
    val contribution: Double? = null,
    val status: PerformanceMetricStatus = PerformanceMetricStatus.INSUFFICIENT_DATA,
)
