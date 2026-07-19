package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.holding.availability.HoldablePolicy
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolution
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolver
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.stereotype.Service

/**
 * Resolves and validates a trade without opening a database transaction around market-data reads.
 *
 * @author RollW
 */
@Service
class TradePlacementPreparer(
    private val tradeDateResolver: TradeDateResolver,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val tradeFeeDetailResolver: TradeFeeDetailResolver,
    private val tradeConstraintsValidator: TradeConstraintsValidator,
    private val tradePriceResolver: TradePriceResolver,
) {

    fun prepare(request: TradePlacementRequest): TradePreparation {
        val tradeDate = tradeDateResolver.resolve(request.instrumentId, request.tradedAt)
        val resolvedFeeDetail = tradeFeeDetailResolver.resolve(
            instrumentId = request.instrumentId,
            tradeDate = tradeDate,
            tradeAmount = positiveMoney(request.amount),
            feeDetail = request.feeDetail,
            totalFee = request.totalFee,
        )
        validateTrade(request.amount, request.manualPrice, request.quantity)
        TradeFeeView.validateForInputAmount(request.amount, resolvedFeeDetail)
        requireHoldable(request.instrumentId)
        val side = sideOf(request.amount)
        tradeConstraintsValidator.validateBeforePricing(
            instrumentId = request.instrumentId,
            tradeDate = tradeDate,
            amount = positiveMoney(request.amount),
            side = side,
            quantity = request.quantity,
        )
        val draft = TradeDraft(
            userId = request.userId,
            instrumentId = request.instrumentId,
            amount = positiveMoney(request.amount),
            tradedAt = request.tradedAt,
            feeDetail = resolvedFeeDetail,
            side = side,
            quantity = request.quantity,
        )
        val priceResolution = tradePriceResolver.resolveResolution(
            request.instrumentId,
            request.tradedAt,
            request.manualPrice,
            request.pricingPolicy,
        )
        if (priceResolution == null) {
            return TradePreparation(
                draft = draft,
                status = TradeStatus.PENDING_PRICE,
                quantity = request.quantity,
                priceResolution = null,
                nativeCurrency = null,
                fxRate = null,
            )
        }
        requirePositivePrice(priceResolution)
        val nativeCurrency = nativeCurrencyOf(request.instrumentId)
        val fxRate = resolveFxRate(request.amount.currency, nativeCurrency, priceResolution.priceDate)
            ?: return TradePreparation(
                draft = draft,
                status = TradeStatus.PENDING_FX,
                quantity = request.quantity,
                priceResolution = priceResolution,
                nativeCurrency = nativeCurrency,
                fxRate = null,
            )
        val feeView = TradeFeeView.resolve(
            amount = request.amount,
            feeDetail = resolvedFeeDetail,
            nativeCurrency = nativeCurrency,
            amountFxRate = fxRate,
            rateDate = priceResolution.priceDate,
            exchangeRateProvider = exchangeRateProvider,
        )
            ?: return TradePreparation(
                draft = draft,
                status = TradeStatus.PENDING_FX,
                quantity = request.quantity,
                priceResolution = priceResolution,
                nativeCurrency = nativeCurrency,
                fxRate = null,
            )
        val tradeQuantity = request.quantity ?: deriveQuantity(side, feeView, priceResolution.price)
        tradeConstraintsValidator.validateQuantity(
            instrumentId = request.instrumentId,
            tradeDate = tradeDate,
            side = side,
            quantity = tradeQuantity,
        )
        return TradePreparation(
            draft = draft,
            status = TradeStatus.SETTLED,
            quantity = tradeQuantity,
            priceResolution = priceResolution,
            nativeCurrency = nativeCurrency,
            fxRate = fxRate,
        )
    }

    private fun requireHoldable(instrumentId: InstrumentId) {
        if (!HoldablePolicy.isHoldable(instrumentId.type)) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSTRUMENT_NOT_HOLDABLE)
        }
    }

    private fun validateTrade(amount: Money, manualPrice: BigDecimal?, quantity: BigDecimal?) {
        if (amount.isZero()) {
            throw StoxioException(PortfolioErrorCode.ERROR_INVALID_TRADE_REQUEST)
        }
        manualPrice?.let {
            if (it <= BigDecimal.ZERO) {
                throw StoxioException(PortfolioErrorCode.ERROR_INVALID_TRADE_REQUEST)
            }
        }
        quantity?.let {
            if (it <= BigDecimal.ZERO) {
                throw StoxioException(PortfolioErrorCode.ERROR_INVALID_TRADE_REQUEST)
            }
        }
    }

    private fun requirePositivePrice(priceResolution: TradePriceResolution) {
        if (priceResolution.price <= BigDecimal.ZERO) {
            throw StoxioException(PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE)
        }
    }

    private fun sideOf(amount: Money): TradeSide {
        if (amount.isPositive()) {
            return TradeSide.BUY
        }
        return TradeSide.SELL
    }

    private fun deriveQuantity(side: TradeSide, feeView: TradeFeeView, price: BigDecimal): BigDecimal {
        if (side == TradeSide.BUY) {
            return feeView.deriveBuyQuantity(price, QUANTITY_SCALE)
        }
        return feeView.deriveSellQuantity(price, QUANTITY_SCALE)
    }

    private fun positiveMoney(amount: Money): Money {
        if (amount.isPositive()) {
            return amount
        }
        return amount.negate()
    }

    private fun nativeCurrencyOf(instrumentId: InstrumentId): String {
        return InstrumentCurrency.of(instrumentId.type, instrumentId.region)
    }

    private fun resolveFxRate(from: String, to: String, date: LocalDate): BigDecimal? {
        if (from.equals(to, ignoreCase = true)) {
            return BigDecimal.ONE
        }
        return runCatching { exchangeRateProvider.rateOnDate(from, to, date) }.getOrNull()
    }

    companion object {
        private const val QUANTITY_SCALE = 4
    }
}
