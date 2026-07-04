package com.lamprism.stoxio.market.currency

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Converts monetary amounts between currencies using foreign-exchange rates sourced from the
 * market data layer (a forex pair's price is its rate).
 *
 * Used to aggregate a multi-currency portfolio into one display currency, both at the latest rate
 * for live valuation and at a historical rate for trade-time accounting.
 *
 * @author RollW
 */
interface ExchangeRateProvider {

    /**
     * Returns the latest rate to convert one unit of [from] into [to], or null when no rate is
     * available. The rate for identical currencies is one.
     */
    fun latestRate(from: String, to: String): BigDecimal?

    /**
     * Returns the rate to convert one unit of [from] into [to] on [date], or null when no rate is
     * available for that date. The rate for identical currencies is one.
     */
    fun rateOnDate(from: String, to: String, date: LocalDate): BigDecimal?

    /**
     * Converts [from] into [toCurrency], optionally at a historical [time] (defaults to the latest
     * rate). If the rate is unavailable, returns the original [from] unchanged so the caller always
     * gets a usable value (in native currency rather than null).
     *
     * @param from the money to convert
     * @param toCurrency ISO 4217 target currency code
     * @param time optional historical point in time for the rate; null means latest
     * @return the converted money, or the original [from] when no rate is available
     */
    fun convert(from: Money, toCurrency: String, time: OffsetDateTime? = null): Money

    /**
     * Sums multiple [Money] values (possibly in different currencies) into a single [Money] in
     * [toCurrency]. Each value is converted individually; values whose rate is unavailable are
     * included at their native currency amount (best effort, avoids data loss).
     *
     * @param values the money values to sum, may be in mixed currencies
     * @param toCurrency ISO 4217 target currency code for the result
     * @return the total in [toCurrency]
     */
    fun sum(values: List<Money>, toCurrency: String): Money
}
