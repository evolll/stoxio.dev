package com.lamprism.stoxio.portfolio.analysis

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.analysis.ProfitLoss

/**
 * A rolled-up view of a user's portfolio in one display currency, with both today and total P/L.
 *
 * @author RollW
 */
data class PortfolioSummary(
    val totalValue: Money,
    val today: ProfitLoss,
    val total: ProfitLoss,
)
