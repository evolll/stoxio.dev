package com.lamprism.stoxio.market.performance

import java.time.LocalDate

/**
 * Maximum drawdown value and its observed lifecycle.
 *
 * @author RollW
 */
data class DrawdownSnapshot(
    val maximumDrawdown: PerformanceMetric = PerformanceMetric(),
    val peakDate: LocalDate? = null,
    val troughDate: LocalDate? = null,
    val recoveryDate: LocalDate? = null,
    val durationObservations: Int? = null,
)
