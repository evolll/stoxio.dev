package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.market.profile.BuyClosedStatus
import com.lamprism.stoxio.market.profile.InstrumentProfileResolver
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraints
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.SellStatus
import com.lamprism.stoxio.market.profile.TradeLargeLimitedConstraints
import com.lamprism.stoxio.market.profile.TradeOpenConstraints
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Applies instrument-level trade constraints to user trade input.
 *
 * @author RollW
 */
@Component
class TradeConstraintsValidator(
    private val instrumentProfileResolver: InstrumentProfileResolver,
    private val exchangeRateProvider: ExchangeRateProvider,
) {
    fun validateBeforePricing(
        instrumentId: InstrumentId,
        tradeDate: LocalDate,
        amount: Money,
        side: TradeSide,
        quantity: BigDecimal?,
    ) {
        val constraints = constraintsOf(instrumentId, tradeDate) ?: return
        if (side == TradeSide.BUY) {
            validateBuyStatus(constraints)
            validateBuyAmount(amount, tradeDate, constraints)
            return
        }
        validateSellStatus(constraints)
        quantity?.let { value -> validateSellQuantity(value, constraints) }
    }

    fun validateQuantity(
        instrumentId: InstrumentId,
        tradeDate: LocalDate,
        side: TradeSide,
        quantity: BigDecimal,
    ) {
        if (side != TradeSide.SELL) {
            return
        }
        val constraints = constraintsOf(instrumentId, tradeDate) ?: return
        validateSellQuantity(quantity, constraints)
    }

    private fun constraintsOf(instrumentId: InstrumentId, tradeDate: LocalDate): InstrumentTradeConstraints? {
        val profile = instrumentProfileResolver.resolveEffective(
            instrumentId = instrumentId,
            type = InstrumentProfileType.TRADE_CONSTRAINTS,
            date = tradeDate,
        ) ?: return null
        return (profile.payload as? InstrumentTradeConstraintsProfile)?.constraints
    }

    private fun validateBuyStatus(constraints: InstrumentTradeConstraints) {
        if (constraints.buyStatus() is BuyClosedStatus) {
            reject()
        }
    }

    private fun validateSellStatus(constraints: InstrumentTradeConstraints) {
        if (constraints.sellStatus() == SellStatus.CLOSED) {
            reject()
        }
    }

    private fun validateBuyAmount(
        amount: Money,
        tradeDate: LocalDate,
        constraints: InstrumentTradeConstraints,
    ) {
        val limits = buyLimitsOf(constraints) ?: return
        limits.minBuyAmount?.let { minimum ->
            if (comparableAmount(amount, minimum.currency, tradeDate).amount < minimum.amount) {
                reject()
            }
        }
        limits.maxBuyAmount?.let { maximum ->
            if (comparableAmount(amount, maximum.currency, tradeDate).amount > maximum.amount) {
                reject()
            }
        }
        limits.buyStepAmount?.let { step ->
            if (!isMultiple(comparableAmount(amount, step.currency, tradeDate).amount, step.amount)) {
                reject()
            }
        }
    }

    private fun validateSellQuantity(quantity: BigDecimal, constraints: InstrumentTradeConstraints) {
        val limits = buyLimitsOf(constraints) ?: return
        limits.minSellQuantity?.let { minimum ->
            if (quantity < minimum) {
                reject()
            }
        }
        limits.sellStepQuantity?.let { step ->
            if (!isMultiple(quantity, step)) {
                reject()
            }
        }
    }

    private fun buyLimitsOf(constraints: InstrumentTradeConstraints): TradeLimits? {
        return when (constraints) {
            is TradeOpenConstraints -> TradeLimits(
                minBuyAmount = constraints.minBuyAmount,
                maxBuyAmount = null,
                minSellQuantity = constraints.minSellQuantity,
                buyStepAmount = constraints.buyStepAmount,
                sellStepQuantity = constraints.sellStepQuantity,
            )

            is TradeLargeLimitedConstraints -> TradeLimits(
                minBuyAmount = constraints.minBuyAmount,
                maxBuyAmount = constraints.maxBuyAmount,
                minSellQuantity = constraints.minSellQuantity,
                buyStepAmount = constraints.buyStepAmount,
                sellStepQuantity = constraints.sellStepQuantity,
            )

            else -> null
        }
    }

    private fun comparableAmount(amount: Money, currency: String, tradeDate: LocalDate): Money {
        if (amount.currency.equals(currency, ignoreCase = true)) {
            return Money.of(amount.amount.abs(), currency)
        }
        val rate = runCatching { exchangeRateProvider.rateOnDate(amount.currency, currency, tradeDate) }
            .getOrElse { throw StoxioException(PortfolioErrorCode.ERROR_FX_RATE_UNAVAILABLE) }
        return Money.of(amount.amount.abs().multiply(rate), currency)
    }

    private fun isMultiple(value: BigDecimal, step: BigDecimal): Boolean {
        if (step <= BigDecimal.ZERO) {
            return true
        }
        return value.remainder(step).compareTo(BigDecimal.ZERO) == 0
    }

    private fun reject() {
        throw StoxioException(PortfolioErrorCode.ERROR_TRADE_RESTRICTED)
    }

    private data class TradeLimits(
        val minBuyAmount: Money?,
        val maxBuyAmount: Money?,
        val minSellQuantity: BigDecimal?,
        val buyStepAmount: Money?,
        val sellStepQuantity: BigDecimal?,
    )
}
