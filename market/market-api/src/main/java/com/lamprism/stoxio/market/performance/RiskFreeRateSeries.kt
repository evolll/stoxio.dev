package com.lamprism.stoxio.market.performance

import java.time.LocalDate

/**
 * Daily risk-free returns aligned to requested observation dates.
 *
 * @author RollW
 */
data class RiskFreeRateSeries(
    val observations: List<PerformanceObservation>,
    val status: RiskFreeRateStatus,
    val source: String? = null,
    val dataDate: LocalDate? = null,
)
