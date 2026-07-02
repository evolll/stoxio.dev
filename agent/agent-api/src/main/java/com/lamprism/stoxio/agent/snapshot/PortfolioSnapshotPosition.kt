package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Captured position row for portfolio directive rendering.
 *
 * @author RollW
 */
data class PortfolioSnapshotPosition(
    val instrumentId: String,
    val name: String,
    val quantity: BigDecimal,
    val costPrice: Money,
    val lastPrice: Money,
    val marketValue: Money,
    val today: PortfolioSnapshotProfitLoss,
    val total: PortfolioSnapshotProfitLoss,
    val pricingStatus: String,
)
