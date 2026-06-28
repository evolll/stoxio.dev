package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandleAdjustmentBasis
import com.lamprism.stoxio.market.ExchangeRateProvider
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.portfolio.event.CashAdjustmentPayload
import com.lamprism.stoxio.portfolio.event.CorrectionPayload
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventPayload
import com.lamprism.stoxio.portfolio.event.QuantityAdjustmentPayload
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service

/**
 * Recomputes native daily P/L facts from trade and event history with stored daily candles.
 *
 * @author RollW
 */
@Service
class DailyPnlRefresherImpl(
    private val dailyPnlSeriesStore: DailyPnlSeriesStore,
    private val tradeRepository: TradeRepository,
    private val portfolioEventRepository: PortfolioEventRepository,
    private val holdingRepository: HoldingRepository,
    private val marketQuery: MarketQuery,
    private val tradeDateResolver: TradeDateResolver,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val clock: Clock,
) : DailyPnlRefresher {

    private val log = LoggerFactory.getLogger(DailyPnlRefresherImpl::class.java)

    @Async
    override fun refresh(userId: Long) {
        val trades = tradeRepository.findSettledByUserId(userId).map { it.toTrade() }
        val instrumentIds = affectedInstrumentIds(userId, trades)
        if (instrumentIds.isEmpty()) {
            return
        }
        val tradesByInstrument = trades.groupBy { it.instrumentId }
        for (instrumentId in instrumentIds) {
            refreshInstrument(userId, instrumentId, tradesByInstrument[instrumentId] ?: emptyList())
        }
    }

    private fun refreshInstrument(userId: Long, instrumentId: InstrumentId, trades: List<Trade>) {
        val portfolioEvents = portfolioEventRepository.findByUser(userId, instrumentId).map { it.toPortfolioEvent() }
        val firstDate = firstDateOf(instrumentId, trades, portfolioEvents) ?: return
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        if (firstDate.isAfter(today)) {
            return
        }

        val inputs = eventInputsOf(instrumentId, trades, portfolioEvents)
        val rows = projectRows(userId, instrumentId, firstDate, today, inputs)

        dailyPnlSeriesStore.replaceFrom(userId, instrumentId, firstDate, rows)
        log.info("Refreshed daily P/L for user {} instrument {} from {} to {}", userId, instrumentId, firstDate, today)
    }

    private fun affectedInstrumentIds(userId: Long, trades: List<Trade>): Set<InstrumentId> {
        val ids = LinkedHashSet<InstrumentId>()
        trades.mapTo(ids) { it.instrumentId }
        holdingRepository.findByUser(userId)
            .mapTo(ids) { InstrumentId.parse(it.instrumentId) }
        portfolioEventRepository.findByUser(userId, null)
            .mapTo(ids) { InstrumentId.parse(it.instrumentId) }
        return ids
    }

    private fun firstDateOf(
        instrumentId: InstrumentId,
        trades: List<Trade>,
        portfolioEvents: List<PortfolioEvent>,
    ): LocalDate? {
        val dates = ArrayList<LocalDate>()
        trades.mapTo(dates) { marketDateOf(instrumentId, it) }
        portfolioEvents.mapTo(dates) { it.eventDate }
        return dates.minOrNull()
    }

    private fun eventInputsOf(
        instrumentId: InstrumentId,
        trades: List<Trade>,
        portfolioEvents: List<PortfolioEvent>,
    ): DailyPnlInputs {
        val inputs = DailyPnlInputs()
        applyTrades(instrumentId, trades, inputs)
        applyPortfolioEvents(portfolioEvents, inputs)
        return inputs
    }

    private fun applyTrades(instrumentId: InstrumentId, trades: List<Trade>, inputs: DailyPnlInputs) {
        for (trade in trades) {
            val quantity = trade.quantity ?: continue
            val signedQuantity = if (trade.side == TradeSide.SELL) {
                quantity.negate()
            } else {
                quantity
            }
            inputs.addTradeQuantity(marketDateOf(instrumentId, trade), signedQuantity)
        }
    }

    private fun applyPortfolioEvents(events: List<PortfolioEvent>, inputs: DailyPnlInputs) {
        for (event in events) {
            applyPortfolioEvent(event, inputs)
        }
    }

    private fun applyPortfolioEvent(event: PortfolioEvent, inputs: DailyPnlInputs) {
        val payload = event.payload
        if (payload is CashAdjustmentPayload) {
            inputs.addCash(event.eventDate, payload.cash)
            return
        }
        if (payload is QuantityAdjustmentPayload) {
            inputs.addEventQuantity(event.eventDate, payload.quantityDelta)
            return
        }
        applyCorrection(event, payload, inputs)
    }

    private fun applyCorrection(event: PortfolioEvent, payload: PortfolioEventPayload, inputs: DailyPnlInputs) {
        if (payload !is CorrectionPayload) {
            return
        }
        payload.cash?.let { inputs.addCash(event.eventDate, it) }
        payload.quantityDelta?.let { inputs.addEventQuantity(event.eventDate, it) }
    }

    private fun projectRows(
        userId: Long,
        instrumentId: InstrumentId,
        firstDate: LocalDate,
        today: LocalDate,
        inputs: DailyPnlInputs,
    ): List<DailyPnlDraft> {
        val candles = candlesSince(instrumentId, firstDate, today)
        val candleMap = candles.associateBy { it.date }
        val tradingDates = candles.map { it.date }.sorted()
        val rows = ArrayList<DailyPnlDraft>()
        var runningQuantity = BigDecimal.ZERO
        var date = firstDate
        while (!date.isAfter(today)) {
            val openingQuantity = runningQuantity
            val tradeQuantityDelta = inputs.tradeQuantity(date)
            val eventQuantityDelta = inputs.eventQuantity(date)
            runningQuantity = nextQuantity(openingQuantity, tradeQuantityDelta, eventQuantityDelta)
            rowForDate(
                userId,
                instrumentId,
                date,
                openingQuantity,
                runningQuantity,
                tradeQuantityDelta,
                eventQuantityDelta,
                candleMap,
                tradingDates,
                inputs,
            )?.let { rows.add(it) }
            date = date.plusDays(1)
        }
        return rows
    }

    private fun candlesSince(instrumentId: InstrumentId, firstDate: LocalDate, today: LocalDate): List<Candle> {
        val dayCount = (today.toEpochDay() - firstDate.toEpochDay() + 2).toInt().coerceAtMost(MAX_CANDLE_FETCH)
        return marketQuery.dailyCandles(instrumentId, dayCount, CandleAdjustmentBasis.RAW)
    }

    private fun nextQuantity(
        openingQuantity: BigDecimal,
        tradeQuantityDelta: BigDecimal,
        eventQuantityDelta: BigDecimal,
    ): BigDecimal {
        return openingQuantity.add(tradeQuantityDelta).add(eventQuantityDelta)
    }

    private fun rowForDate(
        userId: Long,
        instrumentId: InstrumentId,
        date: LocalDate,
        openingQuantity: BigDecimal,
        runningQuantity: BigDecimal,
        tradeQuantityDelta: BigDecimal,
        eventQuantityDelta: BigDecimal,
        candleMap: Map<LocalDate, Candle>,
        tradingDates: List<LocalDate>,
        inputs: DailyPnlInputs,
    ): DailyPnlDraft? {
        val todayCandle = candleMap[date] ?: return null
        if (runningQuantity.signum() == 0 && !inputs.hasCash(date)) {
            return null
        }
        val close = todayCandle.close.amount
        val priceProfitLoss = priceProfitLoss(
            tradingDates,
            candleMap,
            date,
            close,
            openingQuantity,
            runningQuantity,
            tradeQuantityDelta,
            eventQuantityDelta,
        )
        val eventCash = inputs.cashByDate[date]?.sumOf { cash -> convertedAmount(cash, todayCandle.close.currency, date) }
            ?: BigDecimal.ZERO
        return DailyPnlDraft(
            userId = userId,
            instrumentId = instrumentId,
            date = date,
            profitLoss = priceProfitLoss.add(eventCash),
            closeValue = close.multiply(runningQuantity),
            currency = todayCandle.close.currency,
        )
    }

    private fun priceProfitLoss(
        tradingDates: List<LocalDate>,
        candleMap: Map<LocalDate, Candle>,
        date: LocalDate,
        close: BigDecimal,
        openingQuantity: BigDecimal,
        runningQuantity: BigDecimal,
        tradeQuantityDelta: BigDecimal,
        eventQuantityDelta: BigDecimal,
    ): BigDecimal {
        val previousClose = previousClose(tradingDates, candleMap, date) ?: return BigDecimal.ZERO
        if (eventQuantityDelta.signum() == 0) {
            return close.subtract(previousClose).multiply(runningQuantity)
        }
        val carriedQuantity = openingQuantity.add(eventQuantityDelta)
        val carriedValueChange = close.multiply(carriedQuantity).subtract(previousClose.multiply(openingQuantity))
        val tradePriceChange = close.subtract(previousClose).multiply(tradeQuantityDelta)
        return carriedValueChange.add(tradePriceChange)
    }

    private fun convertedAmount(cash: Money, targetCurrency: String, date: LocalDate): BigDecimal {
        if (cash.currency.equals(targetCurrency, ignoreCase = true)) {
            return cash.amount
        }
        val rate = exchangeRateProvider.rateOnDate(cash.currency, targetCurrency, date) ?: return BigDecimal.ZERO
        return cash.amount.multiply(rate)
    }

    private fun previousClose(
        tradingDates: List<LocalDate>,
        candleMap: Map<LocalDate, Candle>,
        date: LocalDate,
    ): BigDecimal? {
        val prior = tradingDates.lastOrNull { it.isBefore(date) } ?: return null
        return candleMap[prior]?.close?.amount
    }

    private fun marketDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }

    private class DailyPnlInputs {
        val tradeQuantityDeltaByDate = HashMap<LocalDate, BigDecimal>()
        val eventQuantityDeltaByDate = HashMap<LocalDate, BigDecimal>()
        val cashByDate = HashMap<LocalDate, MutableList<Money>>()

        fun addTradeQuantity(date: LocalDate, quantity: BigDecimal) {
            tradeQuantityDeltaByDate.merge(date, quantity, BigDecimal::add)
        }

        fun addEventQuantity(date: LocalDate, quantity: BigDecimal) {
            eventQuantityDeltaByDate.merge(date, quantity, BigDecimal::add)
        }

        fun tradeQuantity(date: LocalDate): BigDecimal {
            return tradeQuantityDeltaByDate[date] ?: BigDecimal.ZERO
        }

        fun eventQuantity(date: LocalDate): BigDecimal {
            return eventQuantityDeltaByDate[date] ?: BigDecimal.ZERO
        }

        fun addCash(date: LocalDate, cash: Money) {
            cashByDate.getOrPut(date) { ArrayList() }.add(cash)
        }

        fun hasCash(date: LocalDate): Boolean {
            return cashByDate.containsKey(date)
        }
    }

    companion object {
        private const val MAX_CANDLE_FETCH = 2500
    }
}
