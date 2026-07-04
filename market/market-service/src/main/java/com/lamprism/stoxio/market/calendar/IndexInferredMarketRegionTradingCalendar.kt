package com.lamprism.stoxio.market.calendar

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.InstrumentId
import java.time.Duration
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Infers overseas trading sessions from representative index bars.
 *
 * @author RollW
 */
@Component
class IndexInferredMarketRegionTradingCalendar(
    private val tradingSessionSource: TradingSessionSource,
) : MarketRegionTradingCalendar {

    private val log = LoggerFactory.getLogger(IndexInferredMarketRegionTradingCalendar::class.java)
    private val sessions: Cache<MarketRegion, List<LocalDate>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(INFERRED_TTL_HOURS))
        .build()

    override fun supports(region: MarketRegion): Boolean =
        REPRESENTATIVE_INDEX.containsKey(region)

    override fun isTradingDay(region: MarketRegion, date: LocalDate): Boolean =
        sessionsFor(region).contains(date)

    override fun lastTradingDay(region: MarketRegion, onOrBefore: LocalDate): LocalDate =
        sessionsFor(region)
            .filter { !it.isAfter(onOrBefore) }
            .maxOrNull() ?: onOrBefore

    private fun sessionsFor(region: MarketRegion): List<LocalDate> {
        return sessions.get(region) { loadSessions(it) }
    }

    private fun loadSessions(region: MarketRegion): List<LocalDate> {
        val repIndex = REPRESENTATIVE_INDEX[region] ?: return emptyList()
        val id = InstrumentId.parse(repIndex)
        return runCatching {
            tradingSessionSource.recentSessions(id, INFERRED_LOOKBACK_BARS)
        }.getOrElse { cause ->
            log.warn("Failed to infer {} trading sessions from {}", region, repIndex, cause)
            emptyList()
        }
    }

    companion object {
        private const val INFERRED_TTL_HOURS = 6L
        private const val INFERRED_LOOKBACK_BARS = 120

        private val REPRESENTATIVE_INDEX = mapOf(
            MarketRegion.US to "INDEX.US.NDX",
            MarketRegion.HK to "INDEX.HK.HSI",
        )
    }
}
