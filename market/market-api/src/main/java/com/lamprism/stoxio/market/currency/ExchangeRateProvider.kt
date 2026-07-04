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
     * Returns the latest rate to convert one unit of [from] into [to]. The rate for identical
     * currencies is one. Missing rates are reported as market data errors.
     */
    fun latestRate(from: String, to: String): BigDecimal

    /**
     * Returns the rate to convert one unit of [from] into [to] on [date]. The rate for identical
     * currencies is one. Missing rates are reported as market data errors.
     */
    fun rateOnDate(from: String, to: String, date: LocalDate): BigDecimal

    /**
     * Converts [from] into [toCurrency], optionally at a historical [time] (defaults to the latest
     * rate). Missing rates are reported as market data errors.
     *
     * @param from the money to convert
     * @param toCurrency ISO 4217 target currency code
     * @param time optional historical point in time for the rate; null means latest
     * @return the converted money
     */
    fun convert(from: Money, toCurrency: String, time: OffsetDateTime? = null): Money

    /**
     * Sums multiple [Money] values (possibly in different currencies) into a single [Money] in
     * [toCurrency]. Each value is converted individually; missing rates are reported as market data
     * errors.
     *
     * @param values the money values to sum, may be in mixed currencies
     * @param toCurrency ISO 4217 target currency code for the result
     * @return the total in [toCurrency]
     */
    fun sum(values: List<Money>, toCurrency: String): Money
}
