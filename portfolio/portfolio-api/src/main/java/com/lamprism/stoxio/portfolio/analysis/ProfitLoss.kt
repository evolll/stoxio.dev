package com.lamprism.stoxio.portfolio.analysis

import com.lamprism.stoxio.common.Money

/**
 * A profit-or-loss measurement: an absolute money amount and a percentage.
 *
 * @author RollW
 */
data class ProfitLoss(
    val profitLoss: Money,
    val percent: Double,
)
