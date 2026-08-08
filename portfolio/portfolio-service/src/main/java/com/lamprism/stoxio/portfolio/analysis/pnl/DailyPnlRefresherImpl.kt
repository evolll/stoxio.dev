package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleCoverageStatus
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
import com.lamprism.stoxio.portfolio.projection.PortfolioInstrumentCursor
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.TradeSide
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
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
    private val portfolioInstrumentCursor: PortfolioInstrumentCursor,
    private val settledTradeQuery: SettledTradeQuery,
    private val portfolioEventLog: PortfolioEventLog,
    private val marketQuery: MarketQuery,
    private val tradeDateResolver: TradeDateResolver,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val eventPublisher: ApplicationEventPublisher,
    private val clock: Clock,
    private val dailyPnlCandleBasisPolicy: DailyPnlCandleBasisPolicy,
) : DailyPnlRefresher {

    private val log = LoggerFactory.getLogger(DailyPnlRefresherImpl::class.java)
    private val refreshSlots = ConcurrentHashMap<Long, RefreshSlot>()

    @Async
    override fun refresh(userId: Long): CompletableFuture<Boolean> {
        val slot = requestSlot(userId, force = true, instrumentId = null)
        runIfOwner(userId, slot)
        return slot.result
    }

    @Async
    override fun refresh(userId: Long, instrumentId: InstrumentId): CompletableFuture<Boolean> {
        val slot = requestSlot(userId, force = true, instrumentId = instrumentId)
        runIfOwner(userId, slot)
        return slot.result
    }

    override fun rebuild(userId: Long): Boolean {
        val slot = requestSlot(userId, force = true, instrumentId = null)
        runIfOwner(userId, slot)
        return slot.result.join()
    }

    override fun ensureCurrent(userId: Long): Boolean {
        val slot = requestSlot(userId, force = false, instrumentId = null)
        runIfOwner(userId, slot)
        return slot.result.join()
    }

    private fun requestSlot(userId: Long, force: Boolean, instrumentId: InstrumentId?): RefreshSlot {
        val slot = refreshSlots.compute(userId) { _, current ->
            (current ?: RefreshSlot()).also { slot ->
                synchronized(slot) {
                    if (instrumentId == null) {
                        slot.refreshAllRequested = true
                    } else {
                        slot.requestedInstruments.add(instrumentId)
                    }
                }
                slot.requestedVersion.incrementAndGet()
                if (force) {
                    slot.forceRequested.set(true)
                }
            }
        }!!
        return slot
    }

    private fun runIfOwner(userId: Long, slot: RefreshSlot) {
        if (slot.running.compareAndSet(false, true)) {
            runRefresh(userId, slot)
        }
    }

    private fun runRefresh(userId: Long, slot: RefreshSlot) {
        var refreshedAny = false
        try {
            while (true) {
                val requestedVersion = slot.requestedVersion.get()
                val work = takeWork(slot)
                refreshedAny = refreshWork(userId, work) || refreshedAny
                if (removeIfUnchanged(userId, slot, requestedVersion)) {
                    if (refreshedAny) {
                        eventPublisher.publishEvent(DailyPnlRefreshCompletedEvent(userId))
                    }
                    slot.result.complete(refreshedAny)
                    return
                }
            }
        } catch (cause: Throwable) {
            refreshSlots.remove(userId, slot)
            slot.result.completeExceptionally(cause)
            log.warn("Failed to refresh daily P/L for user {}", userId, cause)
        }
    }

    private fun takeWork(slot: RefreshSlot): RefreshWork {
        return synchronized(slot) {
            val refreshAll = slot.refreshAllRequested
            val instruments = if (refreshAll) {
                emptyList()
            } else {
                slot.requestedInstruments.toList()
            }
            slot.refreshAllRequested = false
            slot.requestedInstruments.clear()
            RefreshWork(
                refreshAll = refreshAll,
                instruments = instruments,
                force = slot.forceRequested.getAndSet(false),
            )
        }
    }

    private fun refreshWork(userId: Long, work: RefreshWork): Boolean {
        if (work.refreshAll) {
            return refreshUser(userId, work.force)
        }
        var refreshedAny = false
        for (instrumentId in work.instruments) {
            refreshedAny = refreshInstrument(userId, instrumentId, work.force) || refreshedAny
        }
        return refreshedAny
    }

    private fun removeIfUnchanged(userId: Long, slot: RefreshSlot, requestedVersion: Long): Boolean {
        if (slot.requestedVersion.get() != requestedVersion) {
            return false
        }
        val removed = AtomicBoolean(false)
        refreshSlots.computeIfPresent(userId) { _, current ->
            if (current === slot && current.requestedVersion.get() == requestedVersion) {
                removed.set(true)
                null
            } else {
                current
            }
        }
        return removed.get()
    }

    private fun refreshUser(userId: Long, force: Boolean): Boolean {
        val instrumentIds = portfolioInstrumentCursor.forUser(userId)
        if (!instrumentIds.hasNext()) {
            return false
        }
        var refreshedAny = false
        while (instrumentIds.hasNext()) {
            val instrumentId = instrumentIds.next()
            refreshedAny = refreshInstrument(userId, instrumentId, force) || refreshedAny
        }
        return refreshedAny
    }

    private fun refreshInstrument(userId: Long, instrumentId: InstrumentId, force: Boolean): Boolean {
        val firstDate = firstDateOf(userId, instrumentId) ?: return false
        val today = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
        if (firstDate.isAfter(today)) {
            return false
        }

        val latestPnlDate = if (force) {
            null
        } else {
            dailyPnlSeriesStore.latestDate(userId, instrumentId)
        }
        if (!force && latestPnlDate != null && hasNoNewCandles(instrumentId, latestPnlDate, today)) {
            return false
        }

        val candles = candlesSince(instrumentId, firstDate, today)
        val latestCandleDate = candles.maxOfOrNull { it.date } ?: return false
        if (!force && latestPnlDate != null) {
            if (!latestPnlDate.isBefore(latestCandleDate)) {
                return false
            }
        }
        val inputs = eventInputsOf(userId, instrumentId)
        val rows = projectRows(userId, instrumentId, firstDate, today, inputs, candles)

        dailyPnlSeriesStore.replaceFrom(userId, instrumentId, firstDate, rows)
        log.info("Refreshed daily P/L for user {} instrument {} from {} to {}", userId, instrumentId, firstDate, today)
        return true
    }

    private fun hasNoNewCandles(
        instrumentId: InstrumentId,
        latestPnlDate: LocalDate,
        today: LocalDate,
    ): Boolean {
        if (!latestPnlDate.isBefore(today)) {
            return true
        }
        val primaryBasis = dailyPnlCandleBasisPolicy.candidatesFor(instrumentId).first()
        val coverage = marketQuery.dailyCandleCoverage(
            instrumentId,
            latestPnlDate.plusDays(1),
            today,
            primaryBasis,
        )
        return coverage.status == CandleCoverageStatus.COMPLETE
    }

    private fun firstDateOf(
        userId: Long,
        instrumentId: InstrumentId,
    ): LocalDate? {
        val firstTradeDate = settledTradeQuery.firstByUserAndInstrument(userId, instrumentId)
            ?.let { trade -> marketDateOf(instrumentId, trade) }
        val firstEventDate = portfolioEventLog.firstByUserAndInstrument(userId, instrumentId)?.eventDate
        return listOfNotNull(firstTradeDate, firstEventDate).minOrNull()
    }

    private fun eventInputsOf(
        userId: Long,
        instrumentId: InstrumentId,
    ): DailyPnlInputs {
        val inputs = DailyPnlInputs()
        applyTrades(userId, instrumentId, inputs)
        applyPortfolioEvents(userId, instrumentId, inputs)
        return inputs
    }

    private fun applyTrades(userId: Long, instrumentId: InstrumentId, inputs: DailyPnlInputs) {
        val trades = CursorIterator<Trade> { cursor ->
            settledTradeQuery.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
        }
        while (trades.hasNext()) {
            val trade = trades.next()
            val quantity = trade.quantity ?: continue
            val signedQuantity = if (trade.side == TradeSide.SELL) {
                quantity.negate()
            } else {
                quantity
            }
            inputs.addTradeQuantity(marketDateOf(instrumentId, trade), signedQuantity)
        }
    }

    private fun applyPortfolioEvents(userId: Long, instrumentId: InstrumentId, inputs: DailyPnlInputs) {
        val events = CursorIterator<PortfolioEvent> { cursor ->
            portfolioEventLog.byUserAndInstrumentAfter(userId, instrumentId, cursor, SOURCE_BATCH_SIZE)
        }
        while (events.hasNext()) {
            applyPortfolioEvent(events.next(), inputs)
        }
    }

    private fun applyPortfolioEvent(event: PortfolioEvent, inputs: DailyPnlInputs) {
        for (cash in event.payload.cashAdjustments()) {
            inputs.addCash(event.eventDate, cash)
        }
        val quantityDelta = event.payload.quantityChange()
        if (quantityDelta.signum() != 0) {
            inputs.addEventQuantity(event.eventDate, quantityDelta)
        }
    }

    private fun projectRows(
        userId: Long,
        instrumentId: InstrumentId,
        firstDate: LocalDate,
        today: LocalDate,
        inputs: DailyPnlInputs,
        candles: List<Candle>,
    ): List<DailyPnlDraft> {
        val candleMap = candles.associateBy { it.date }
        val rows = ArrayList<DailyPnlDraft>()
        var runningQuantity = BigDecimal.ZERO
        var previousClose: BigDecimal? = null
        var date = firstDate
        while (!date.isAfter(today)) {
            val openingQuantity = runningQuantity
            val tradeQuantityDelta = inputs.tradeQuantity(date)
            val eventQuantityDelta = inputs.eventQuantity(date)
            runningQuantity = nextQuantity(openingQuantity, tradeQuantityDelta, eventQuantityDelta)
            val candle = candleMap[date]
            if (candle != null) {
                rowForDate(
                    userId,
                    instrumentId,
                    date,
                    openingQuantity,
                    runningQuantity,
                    tradeQuantityDelta,
                    eventQuantityDelta,
                    candle,
                    previousClose,
                    inputs,
                )?.let { row -> rows.add(row) }
                previousClose = candle.close.amount
            }
            date = date.plusDays(1)
        }
        return rows
    }

    private fun candlesSince(instrumentId: InstrumentId, firstDate: LocalDate, today: LocalDate): List<Candle> {
        for (basis in dailyPnlCandleBasisPolicy.candidatesFor(instrumentId)) {
            val candles = marketQuery.candles(
                instrumentId,
                CandlePeriod.DAILY,
                firstDate,
                today,
                basis,
            )
            if (candles.isNotEmpty()) {
                return candles
            }
        }
        return emptyList()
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
        todayCandle: Candle,
        previousClose: BigDecimal?,
        inputs: DailyPnlInputs,
    ): DailyPnlDraft? {
        if (runningQuantity.signum() == 0 &&
            tradeQuantityDelta.signum() == 0 &&
            eventQuantityDelta.signum() == 0 &&
            !inputs.hasCash(date)
        ) {
            return null
        }
        val close = todayCandle.close.amount
        val priceProfitLoss = priceProfitLoss(
            previousClose,
            close,
            openingQuantity,
            runningQuantity,
            tradeQuantityDelta,
            eventQuantityDelta,
        )
        val eventCash =
            inputs.cashByDate[date]?.sumOf { cash -> convertedAmount(cash, todayCandle.close.currency, date) }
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
        previousClose: BigDecimal?,
        close: BigDecimal,
        openingQuantity: BigDecimal,
        runningQuantity: BigDecimal,
        tradeQuantityDelta: BigDecimal,
        eventQuantityDelta: BigDecimal,
    ): BigDecimal {
        val priorClose = previousClose ?: return BigDecimal.ZERO
        if (eventQuantityDelta.signum() == 0) {
            return close.subtract(priorClose).multiply(runningQuantity)
        }
        val carriedQuantity = openingQuantity.add(eventQuantityDelta)
        val carriedValueChange = close.multiply(carriedQuantity).subtract(priorClose.multiply(openingQuantity))
        val tradePriceChange = close.subtract(priorClose).multiply(tradeQuantityDelta)
        return carriedValueChange.add(tradePriceChange)
    }

    private fun convertedAmount(cash: Money, targetCurrency: String, date: LocalDate): BigDecimal {
        if (cash.currency.equals(targetCurrency, ignoreCase = true)) {
            return cash.amount
        }
        return cash.amount.multiply(exchangeRateProvider.rateOnDate(cash.currency, targetCurrency, date))
    }

    private fun marketDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }

    private class CursorIterator<T>(
        private val batchLoader: (T?) -> List<T>,
    ) : Iterator<T> {
        private var currentBatch: List<T> = emptyList()
        private var currentIndex = 0
        private var cursor: T? = null
        private var exhausted = false

        override fun hasNext(): Boolean {
            while (currentIndex >= currentBatch.size && !exhausted) {
                currentBatch = batchLoader(cursor)
                currentIndex = 0
                if (currentBatch.size < SOURCE_BATCH_SIZE) {
                    exhausted = true
                }
                cursor = currentBatch.lastOrNull()
            }
            return currentIndex < currentBatch.size
        }

        override fun next(): T {
            if (!hasNext()) {
                throw NoSuchElementException()
            }
            return currentBatch[currentIndex++]
        }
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

    private class RefreshSlot {
        val requestedVersion = AtomicLong()
        val running = AtomicBoolean()
        val forceRequested = AtomicBoolean()
        val result = CompletableFuture<Boolean>()
        val requestedInstruments = LinkedHashSet<InstrumentId>()
        var refreshAllRequested = false
    }

    private data class RefreshWork(
        val refreshAll: Boolean,
        val instruments: List<InstrumentId>,
        val force: Boolean,
    )

    companion object {
        private const val SOURCE_BATCH_SIZE = 100
    }

}
