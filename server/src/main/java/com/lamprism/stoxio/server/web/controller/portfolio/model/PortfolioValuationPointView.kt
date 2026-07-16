package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioValuationPoint
import java.time.LocalDate

/**
 * Web projection of one end-of-day holdings valuation.
 *
 * @author RollW
 */
data class PortfolioValuationPointView(
    val date: LocalDate,
    val totalValue: Money,
) {
    companion object {
        @JvmStatic
        fun from(point: PortfolioValuationPoint): PortfolioValuationPointView = PortfolioValuationPointView(
            date = point.date,
            totalValue = point.totalValue,
        )
    }
}
