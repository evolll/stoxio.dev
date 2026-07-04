package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/**
 * Fee-aware native notional view of a trade.
 *
 * @author RollW
 */
class TradeFeeView private constructor(
    private val grossNotional: Money,
    private val includedFee: Money,
) {

    fun tradableNotional(): Money {
        return grossNotional - includedFee
    }

    fun grossNotional(): Money {
        return grossNotional
    }

    fun holdingCost(): Money {
        return grossNotional
    }

    fun deriveBuyQuantity(price: BigDecimal, scale: Int): BigDecimal {
        val tradableAmount = tradableNotional().amount
        if (tradableAmount <= BigDecimal.ZERO) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_FEE)
        }
        return tradableAmount.divide(price, scale, RoundingMode.HALF_UP)
    }

    fun deriveSellQuantity(price: BigDecimal, scale: Int): BigDecimal {
        return grossNotional.amount.divide(price, scale, RoundingMode.HALF_UP)
    }

    companion object {
        fun validateForInputAmount(amount: Money, feeDetail: FeeDetail?) {
            if (feeDetail == null) {
                return
            }
            validateLines(feeDetail)
            validateSameCurrencyIncludedFee(amount, feeDetail)
        }

        private fun validateLines(feeDetail: FeeDetail) {
            for (line in feeDetail.lines) {
                if (line.amount.amount <= BigDecimal.ZERO) {
                    throw StoxioException(PortfolioErrorCode.ERROR_INVALID_FEE)
                }
            }
        }

        fun resolve(
            amount: Money,
            feeDetail: FeeDetail?,
            nativeCurrency: String,
            amountFxRate: BigDecimal,
            rateDate: LocalDate,
            exchangeRateProvider: ExchangeRateProvider,
        ): TradeFeeView? {
            validateForInputAmount(amount, feeDetail)
            val grossNotional = Money.of(amount.amount.abs().multiply(amountFxRate), nativeCurrency)
            val includedFee = includedFee(feeDetail, nativeCurrency, rateDate, exchangeRateProvider) ?: return null
            if (includedFee.amount > grossNotional.amount) {
                throw StoxioException(PortfolioErrorCode.ERROR_INVALID_FEE)
            }
            return TradeFeeView(grossNotional, includedFee)
        }

        private fun validateSameCurrencyIncludedFee(amount: Money, feeDetail: FeeDetail) {
            if (feeDetail.inclusion != FeeInclusion.INCLUDED) {
                return
            }
            var sameCurrencyTotal = BigDecimal.ZERO
            for (line in feeDetail.lines) {
                if (line.amount.currency.equals(amount.currency, ignoreCase = true)) {
                    sameCurrencyTotal = sameCurrencyTotal.add(line.amount.amount)
                }
            }
            if (sameCurrencyTotal > amount.amount.abs()) {
                throw StoxioException(PortfolioErrorCode.ERROR_INVALID_FEE)
            }
        }

        private fun includedFee(
            feeDetail: FeeDetail?,
            nativeCurrency: String,
            rateDate: LocalDate,
            exchangeRateProvider: ExchangeRateProvider,
        ): Money? {
            if (feeDetail?.inclusion != FeeInclusion.INCLUDED) {
                return Money.zero(nativeCurrency)
            }
            var total = BigDecimal.ZERO
            for (line in feeDetail.lines) {
                val rate = rateOf(line.amount.currency, nativeCurrency, rateDate, exchangeRateProvider) ?: return null
                total = total.add(line.amount.amount.multiply(rate))
            }
            return Money.of(total, nativeCurrency)
        }

        private fun rateOf(
            from: String,
            to: String,
            date: LocalDate,
            exchangeRateProvider: ExchangeRateProvider,
        ): BigDecimal? {
            if (from.equals(to, ignoreCase = true)) {
                return BigDecimal.ONE
            }
            return runCatching { exchangeRateProvider.rateOnDate(from, to, date) }.getOrNull()
        }
    }
}
