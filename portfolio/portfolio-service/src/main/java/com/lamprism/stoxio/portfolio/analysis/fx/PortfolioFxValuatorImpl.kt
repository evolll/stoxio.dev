package com.lamprism.stoxio.portfolio.analysis.fx

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.MultiCurrencyMoney
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Default portfolio FX projector. Missing rates stay explicit instead of re-labeling native money as
 * the requested display currency.
 *
 * @author RollW
 */
@Service
class PortfolioFxValuatorImpl(
    private val exchangeRateProvider: ExchangeRateProvider,
) : PortfolioFxValuator {

    override fun current(values: MultiCurrencyMoney, displayCurrency: String): FxProjection {
        return project(values, displayCurrency, null)
    }

    override fun historical(values: MultiCurrencyMoney, displayCurrency: String, date: LocalDate): FxProjection {
        return project(values, displayCurrency, date)
    }

    private fun project(values: MultiCurrencyMoney, displayCurrency: String, date: LocalDate?): FxProjection {
        val targetCurrency = displayCurrency.uppercase()
        var convertedTotal = BigDecimal.ZERO
        var convertedCount = 0
        var sameCurrencyCount = 0
        var missingCount = 0
        for (money in values.components()) {
            if (money.currency.equals(targetCurrency, ignoreCase = true)) {
                convertedTotal = convertedTotal.add(money.amount)
                sameCurrencyCount++
                continue
            }
            val rate = rateFor(money.currency, targetCurrency, date)
            if (rate == null) {
                missingCount++
                continue
            }
            convertedTotal = convertedTotal.add(money.amount.multiply(rate))
            convertedCount++
        }

        return FxProjection(
            source = values,
            target = Money.of(convertedTotal, targetCurrency),
            status = statusOf(convertedCount, sameCurrencyCount, missingCount),
        )
    }

    private fun rateFor(from: String, to: String, date: LocalDate?): BigDecimal? {
        if (date == null) {
            return runCatching { exchangeRateProvider.latestRate(from, to) }.getOrNull()
        }
        return runCatching { exchangeRateProvider.rateOnDate(from, to, date) }.getOrNull()
    }

    private fun statusOf(convertedCount: Int, sameCurrencyCount: Int, missingCount: Int): FxConversionStatus {
        if (missingCount > 0 && convertedCount + sameCurrencyCount == 0) {
            return FxConversionStatus.MISSING_RATE
        }
        if (missingCount > 0) {
            return FxConversionStatus.PARTIAL
        }
        if (convertedCount == 0) {
            return FxConversionStatus.SAME_CURRENCY
        }
        return FxConversionStatus.CONVERTED
    }
}
