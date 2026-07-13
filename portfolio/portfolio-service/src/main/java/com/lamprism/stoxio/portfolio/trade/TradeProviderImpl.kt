package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.holding.availability.HoldablePolicy
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolution
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolver
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.stereotype.Service

/**
 * Repository-backed trade provider.
 *
 * @author RollW
 */
@Service
class TradeProviderImpl(
    private val tradeRepository: TradeRepository,
    private val tradePriceResolver: TradePriceResolver,
    private val tradeDateResolver: TradeDateResolver,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val tradeFeeDetailResolver: TradeFeeDetailResolver,
    private val tradeConstraintsValidator: TradeConstraintsValidator,
    private val tradeStateWriter: TradeStateWriter,
    private val instrumentWatchCollector: InstrumentWatchCollector,
) : TradeProvider {

    override fun place(
        userId: Long,
        instrumentId: InstrumentId,
        amount: Money,
        tradedAt: OffsetDateTime,
        manualPrice: BigDecimal?,
        quantity: BigDecimal?,
        feeDetail: FeeDetail?,
        totalFee: Money?,
    ): Trade {
        val tradeDate = tradeDateResolver.resolve(instrumentId, tradedAt)
        val resolvedFeeDetail = tradeFeeDetailResolver.resolve(
            instrumentId = instrumentId,
            tradeDate = tradeDate,
            tradeAmount = positiveMoney(amount),
            feeDetail = feeDetail,
            totalFee = totalFee,
        )
        validateTrade(amount, manualPrice, quantity)
        TradeFeeView.validateForInputAmount(amount, resolvedFeeDetail)
        requireHoldable(instrumentId)
        val side = sideOf(amount)
        tradeConstraintsValidator.validateBeforePricing(
            instrumentId = instrumentId,
            tradeDate = tradeDate,
            amount = positiveMoney(amount),
            side = side,
            quantity = quantity,
        )
        val draft = TradeDraft(
            userId = userId,
            instrumentId = instrumentId,
            amount = positiveMoney(amount),
            tradedAt = tradedAt,
            feeDetail = resolvedFeeDetail,
            side = side,
            quantity = quantity,
        )
        val priceResolution = tradePriceResolver.resolveResolution(
            instrumentId,
            tradedAt,
            manualPrice,
        )
        if (priceResolution == null) {
            return tradeStateWriter.recordPending(draft)
        }
        requirePositivePrice(priceResolution)
        val nativeCurrency = nativeCurrencyOf(instrumentId)
        val fxRate = resolveFxRate(amount.currency, nativeCurrency, priceResolution.priceDate)
        if (fxRate == null) {
            return tradeStateWriter.recordPendingFx(draft, priceResolution, nativeCurrency)
        }
        val feeView = TradeFeeView.resolve(
            amount = amount,
            feeDetail = resolvedFeeDetail,
            nativeCurrency = nativeCurrency,
            amountFxRate = fxRate,
            rateDate = priceResolution.priceDate,
            exchangeRateProvider = exchangeRateProvider,
        )
        if (feeView == null) {
            return tradeStateWriter.recordPendingFx(draft, priceResolution, nativeCurrency)
        }
        val tradeQuantity = quantity ?: deriveQuantity(side, feeView, priceResolution.price)
        tradeConstraintsValidator.validateQuantity(
            instrumentId = instrumentId,
            tradeDate = tradeDate,
            side = side,
            quantity = tradeQuantity,
        )
        val trade = tradeStateWriter.recordSettled(
            draft = draft,
            quantity = tradeQuantity,
            priceResolution = priceResolution,
            nativeCurrency = nativeCurrency,
            fxRate = fxRate,
        )
        if (side == TradeSide.BUY) {
            instrumentWatchCollector.collect(instrumentId)
        }
        return trade
    }

    override fun get(userId: Long, tradeId: String): Trade {
        val entity = tradeRepository.findByResourceIdAndUserId(tradeId, userId)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_TRADE_NOT_FOUND)
        return entity.toTrade()
    }

    override fun list(
        userId: Long,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
        limit: Int?,
    ): List<Trade> {
        return tradeRepository.findByUserId(
            userId = userId,
            instrumentId = instrumentId,
            side = side,
            status = status,
            startTime = startTime,
            endTime = endTime,
            limit = limit,
        ).map { it.toTrade() }
    }

    override fun page(
        userId: Long,
        pageRequest: PageRequest,
        instrumentId: InstrumentId?,
        side: TradeSide?,
        status: TradeStatus?,
        startTime: OffsetDateTime?,
        endTime: OffsetDateTime?,
    ): Page<Trade> {
        return tradeRepository.findByUserId(
            userId = userId,
            pageRequest = pageRequest,
            instrumentId = instrumentId,
            side = side,
            status = status,
            startTime = startTime,
            endTime = endTime,
        ).map { it.toTrade() }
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
