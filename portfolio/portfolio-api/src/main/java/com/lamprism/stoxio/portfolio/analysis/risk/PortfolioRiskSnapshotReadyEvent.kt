package com.lamprism.stoxio.portfolio.analysis.risk

/**
 * Published after a portfolio's daily P/L timeline has been rebuilt successfully.
 *
 * @author RollW
 */
data class PortfolioRiskSnapshotReadyEvent(
    val userId: Long,
    val snapshot: PortfolioRiskSnapshot,
)
