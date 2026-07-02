package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.common.Money

/**
 * Captured absolute and percentage portfolio movement.
 *
 * @author RollW
 */
data class PortfolioSnapshotProfitLoss(
    val profitLoss: Money,
    val percent: Double,
)
