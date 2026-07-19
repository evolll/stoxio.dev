package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.candle.persistence.CandleEntity
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import com.lamprism.stoxio.market.quote.PriceDataCollectorRegistry
import java.time.Clock
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Default trading session source backed by stored candles with collector fallback.
 *
 * @author RollW
 */
@Component
class TradingSessionSourceImpl(
    private val candleRepository: CandleRepository,
    private val priceDataCollectorRegistry: PriceDataCollectorRegistry,
    private val clock: Clock,
) : TradingSessionSource {

    private val log = LoggerFactory.getLogger(TradingSessionSourceImpl::class.java)

    override fun recentSessions(id: InstrumentId, limit: Int): List<LocalDate> {
        val stored = candleRepository.recentByCode(id, limit)
        if (hasUsableSeries(id, stored, limit)) {
            return stored.map { it.barAt.toLocalDate() }
        }
        val endDate = MarketRegion.tradeDateOf(id.region, clock.instant())
        val startDate = endDate.minusDays(lookbackDays(limit))
        val fetched = priceDataCollectorRegistry.candleCollectors(
            id,
            CandlePeriod.DAILY,
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
        )
            .firstNotNullOfOrNull { collector ->
                runCatching {
                    collector.fetchCandles(
                        id,
                        CandlePeriod.DAILY,
                        startDate,
                        endDate,
                        CandleAdjustmentBasis.FORWARD_ADJUSTED,
                    )
                }
                    .onFailure { cause ->
                        log.debug(
                            "Trading session inference skipped for {} via {}: {}",
                            id.canonical,
                            collector.sourceName,
                            cause.message,
                        )
                    }
                    .getOrDefault(emptyList())
                    .takeIf { it.isNotEmpty() }
            }

        if (fetched != null) {
            return fetched.map { it.date }
        }
        return stored.map { it.barAt.toLocalDate() }
    }

    private fun hasUsableSeries(id: InstrumentId, stored: List<CandleEntity>, limit: Int): Boolean {
        if (stored.isEmpty()) {
            return false
        }
        val newest = stored.last().barAt.toLocalDate()
        val staleBefore = MarketRegion.tradeDateOf(id.region, clock.instant()).minusDays(STALE_SESSION_DAYS)
        if (newest.isBefore(staleBefore)) {
            return false
        }
        return stored.size >= minOf(limit, MIN_SESSION_BARS)
    }

    private fun lookbackDays(limit: Int): Long {
        return limit.toLong() * CALENDAR_DAYS_PER_TRADING_WEEK / TRADING_DAYS_PER_WEEK + CALENDAR_DAYS_BUFFER
    }

    companion object {
        private const val STALE_SESSION_DAYS = 5L
        private const val MIN_SESSION_BARS = 5
        private const val TRADING_DAYS_PER_WEEK = 5L
        private const val CALENDAR_DAYS_PER_TRADING_WEEK = 7L
        private const val CALENDAR_DAYS_BUFFER = 14L
    }
}
