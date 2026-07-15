package com.lamprism.stoxio.market.performance

import java.time.LocalDate

/**
 * Resolves point-in-time risk-free returns without using future observations.
 *
 * @author RollW
 */
interface RiskFreeRateProvider {
    fun dailyReturns(
        currency: String,
        tenor: RiskFreeRateTenor,
        observationDates: List<LocalDate>,
        annualizationFactor: Int,
    ): RiskFreeRateSeries
}
