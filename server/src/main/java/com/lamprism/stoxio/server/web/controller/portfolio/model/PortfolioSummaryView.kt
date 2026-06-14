package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.PortfolioSummary
import com.lamprism.stoxio.portfolio.ProfitLoss

/**
 * @author RollW
 */
data class PortfolioSummaryView(
    val totalValue: Money,
    val today: ProfitLoss,
    val total: ProfitLoss,
) {
    companion object {

        @JvmStatic
        fun from(summary: PortfolioSummary): PortfolioSummaryView = PortfolioSummaryView(
            totalValue = summary.totalValue,
            today = summary.today,
            total = summary.total,
        )
    }
}
