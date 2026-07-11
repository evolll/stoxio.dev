package com.lamprism.stoxio.portfolio.analysis.risk

/**
 * Pairwise return correlation for two held instruments.
 *
 * @author RollW
 */
data class PortfolioCorrelation(
    val firstInstrumentId: String,
    val secondInstrumentId: String,
    val correlation: Double,
    val commonDays: Int,
)
