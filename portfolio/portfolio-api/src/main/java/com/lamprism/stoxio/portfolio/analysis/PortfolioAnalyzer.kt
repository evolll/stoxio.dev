package com.lamprism.stoxio.portfolio.analysis

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Read side of the portfolio: enriches a user's holdings with live quotes and rolls them up into
 * totals, expressing money in a chosen display currency.
 *
 * The display currency is supplied by the caller (resolved from the user's preference at the web
 * layer) so this module stays independent of the user module. Positions whose rate to the display
 * currency is unavailable keep their native-currency value and are flagged, rather than being summed
 * across currencies.
 *
 * @author RollW
 */
interface PortfolioAnalyzer {

    /**
     * Returns [userId]'s holdings as positions enriched with their latest quote, with money fields
     * converted to [displayCurrency] when a rate is available. Holdings whose quote is unavailable
     * are still returned with [PortfolioPositionPricingStatus.QUOTE_UNAVAILABLE]; quote-derived
     * money fields are placeholders and should not be displayed as live prices.
     */
    fun positions(userId: Long, displayCurrency: String): List<PortfolioPosition>

    /**
     * Finds one position for [instrumentId], returning null when the user has no active holding for it.
     */
    fun findPosition(userId: Long, instrumentId: InstrumentId, displayCurrency: String): PortfolioPosition?

    /**
     * Returns a rolled-up summary of [userId]'s portfolio in [displayCurrency]. Only positions with
     * [PortfolioPositionPricingStatus.PRICED] contribute to quote-derived totals.
     */
    fun summary(userId: Long, displayCurrency: String): PortfolioSummary

    /**
     * Returns stored daily P/L entries for [userId]'s portfolio between [start] and [end],
     * in [displayCurrency].
     */
    fun calendar(userId: Long, displayCurrency: String, start: LocalDate, end: LocalDate): List<PortfolioCalendarEntry>
}
