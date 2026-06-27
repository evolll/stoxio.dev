package com.lamprism.stoxio.portfolio.analysis

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.analysis.PortfolioPositionPricingStatus
import com.lamprism.stoxio.portfolio.analysis.ProfitLoss
import java.math.BigDecimal

/**
 * A holding enriched with its live quote, exposing market value and profit/loss in two dimensions:
 * today (single-day move) and total (vs cost basis).
 *
 * @author RollW
 */
data class PortfolioPosition(
    val instrumentId: InstrumentId,
    val name: String,
    val quantity: BigDecimal,
    val costPrice: Money,
    val lastPrice: Money,
    val marketValue: Money,
    val today: ProfitLoss,
    val total: ProfitLoss,
    val pricingStatus: PortfolioPositionPricingStatus,
)
