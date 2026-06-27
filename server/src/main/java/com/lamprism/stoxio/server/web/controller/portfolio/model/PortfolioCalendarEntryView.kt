package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.analysis.PortfolioCalendarEntry
import java.time.LocalDate

/**
 * @author RollW
 */
data class PortfolioCalendarEntryView(
    val date: LocalDate,
    val profitLoss: Double,
    val percent: Double,
    val currency: String,
) {
    companion object {

        @JvmStatic
        fun from(entry: PortfolioCalendarEntry): PortfolioCalendarEntryView = PortfolioCalendarEntryView(
            date = entry.date,
            profitLoss = entry.profitLoss.amount.toDouble(),
            percent = entry.percent,
            currency = entry.profitLoss.currency,
        )
    }
}
