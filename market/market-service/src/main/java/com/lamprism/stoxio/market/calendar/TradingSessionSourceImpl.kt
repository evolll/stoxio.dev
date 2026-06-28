package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.collector.CollectorRegistry
import com.lamprism.stoxio.market.persistence.CandleEntity
import com.lamprism.stoxio.market.persistence.CandleRepository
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
    private val collectorRegistry: CollectorRegistry,
) : TradingSessionSource {

    private val log = LoggerFactory.getLogger(TradingSessionSourceImpl::class.java)

    override fun recentSessions(id: InstrumentId, limit: Int): List<LocalDate> {
        val stored = candleRepository.recentByCode(id, limit)
        if (hasUsableSeries(stored, limit)) {
            return stored.map { it.barAt.toLocalDate() }
        }
        val fetched = collectorRegistry.candleCollectors(id.type, id.region)
            .firstNotNullOfOrNull { collector ->
                runCatching { collector.fetchDailyCandles(id, limit) }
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

    private fun hasUsableSeries(stored: List<CandleEntity>, limit: Int): Boolean {
        if (stored.isEmpty()) {
            return false
        }
        val newest = stored.last().barAt.toLocalDate()
        if (newest.isBefore(LocalDate.now().minusDays(STALE_SESSION_DAYS))) {
            return false
        }
        return stored.size >= minOf(limit, MIN_SESSION_BARS)
    }

    companion object {
        private const val STALE_SESSION_DAYS = 5L
        private const val MIN_SESSION_BARS = 5
    }
}
