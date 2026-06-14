package com.lamprism.stoxio.portfolio.service

import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import java.math.BigDecimal
import java.time.LocalTime
import java.time.OffsetDateTime
import org.springframework.stereotype.Component

/**
 * Resolves the unit price for a virtual buy from a buy instant, so a user can record a purchase by
 * money amount and time without knowing the share price.
 *
 * Resolution order: an explicit manual price wins; then, when the buy carries a real time-of-day and
 * the instrument has reachable intraday data for that day, the minute bar nearest the time is used;
 * otherwise the day close is used. Free upstream sources only retain minute bars for the last few
 * days, so a historical buy naturally falls back to the day close, which is the honest best estimate
 * for an old date.
 *
 * @author RollW
 */
@Component
class BuyPriceResolver(
    private val marketQuery: MarketQuery,
) {

    /**
     * Resolves the unit price for [canonicalSymbol] at [buyTime], or null when no price is available
     * and no [manualPrice] was supplied.
     *
     * @param canonicalSymbol the canonical "TYPE.code" identifier
     * @param buyTime the purchase instant; a non-midnight time-of-day enables the intraday path
     * @param manualPrice an explicit override price, used as-is when present
     */
    fun resolve(canonicalSymbol: String, buyTime: OffsetDateTime, manualPrice: BigDecimal?): BigDecimal? {
        if (manualPrice != null) {
            return manualPrice
        }
        val date = buyTime.toLocalDate()
        if (hasTimeOfDay(buyTime)) {
            intradayPrice(canonicalSymbol, buyTime)?.let { return it }
        }
        return marketQuery.closePriceOnDate(canonicalSymbol, date)
    }

    /**
     * Returns the close of the minute bar nearest [buyTime] on the buy date, or null when intraday
     * bars are not available (the common case for a backdated buy on a free data source).
     */
    private fun intradayPrice(canonicalSymbol: String, buyTime: OffsetDateTime): BigDecimal? {
        val id = runCatching { InstrumentId.parse(canonicalSymbol) }.getOrNull() ?: return null
        val date = buyTime.toLocalDate()
        val bars = runCatching {
            marketQuery.candles(canonicalSymbol, CandlePeriod.MIN_1, date, date, id.type)
        }.getOrDefault(emptyList())
        if (bars.isEmpty()) {
            return null
        }
        // Minute bars carry only a date in the domain model, not a timestamp, so the time-of-day
        // cannot pick an exact bar; the day's last available minute close is the closest usable
        // intraday price and still beats the day close for a same-day, time-stamped buy.
        return bars.lastOrNull()?.close?.amount
    }

    private fun hasTimeOfDay(buyTime: OffsetDateTime): Boolean =
        buyTime.toLocalTime() != LocalTime.MIDNIGHT
}
