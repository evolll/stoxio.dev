package com.lamprism.stoxio.portfolio.analysis.performance

/**
 * Annualized money-weighted return calculated with XIRR.
 *
 * @author RollW
 */
data class MoneyWeightedReturn(
    val value: Double? = null,
    val status: MoneyWeightedReturnStatus = MoneyWeightedReturnStatus.INSUFFICIENT_CASH_FLOWS,
)
