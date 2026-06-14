package com.lamprism.stoxio.portfolio

import com.lamprism.stoxio.common.Money

/**
 * A rolled-up view of a user's portfolio in one display currency, with both today and total P/L.
 */
data class PortfolioSummary(
    val totalValue: Money,
    val today: ProfitLoss,
    val total: ProfitLoss,
)
