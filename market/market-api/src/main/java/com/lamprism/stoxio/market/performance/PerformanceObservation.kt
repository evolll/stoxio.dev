package com.lamprism.stoxio.market.performance

import java.time.LocalDate

/**
 * One dated simple return observation.
 *
 * @author RollW
 */
data class PerformanceObservation(
    val date: LocalDate,
    val returnValue: Double,
)
