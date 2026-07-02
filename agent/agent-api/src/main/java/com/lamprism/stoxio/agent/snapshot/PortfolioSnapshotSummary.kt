package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.common.Money

/**
 * Portfolio summary captured for directive rendering.
 *
 * @author RollW
 */
data class PortfolioSnapshotSummary(
    val totalValue: Money,
    val today: PortfolioSnapshotProfitLoss,
    val total: PortfolioSnapshotProfitLoss,
)
