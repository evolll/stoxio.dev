package com.lamprism.stoxio.portfolio.analysis.fx

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.MultiCurrencyMoney
import java.time.LocalDate

/**
 * Projects native portfolio money into a display currency using the rate policy for each valuation
 * semantic.
 *
 * @author RollW
 */
interface PortfolioFxValuator {
    fun current(values: MultiCurrencyMoney, displayCurrency: String): FxProjection

    fun historical(values: MultiCurrencyMoney, displayCurrency: String, date: LocalDate): FxProjection

    fun current(money: Money, displayCurrency: String): FxProjection {
        return current(money.toMultiCurrencyMoney(), displayCurrency)
    }

    fun historical(money: Money, displayCurrency: String, date: LocalDate): FxProjection {
        return historical(money.toMultiCurrencyMoney(), displayCurrency, date)
    }
}
