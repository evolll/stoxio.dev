package com.lamprism.stoxio.market.calendar

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.TradingCalendar
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Lazy
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Default trading calendar.
 *
 * China sessions come from a packaged holiday calendar (the same dataset AKShare ships), loaded once
 * into a sorted set. US and Hong Kong have no clean free holiday feed, so their sessions are inferred
 * from a representative index's daily bars: a date is a session when that index has a bar for it. The
 * inferred sessions are cached per region for a short window because the underlying bars only change
 * once a day, and resolving them hits the database or upstream.
 *
 * MarketQuery is injected lazily because it lives in the same module and the calendar is consulted
 * from the read path; the lazy proxy keeps bean wiring free of an initialization cycle.
 *
 * @author RollW
 */
@Service
class TradingCalendarImpl(
    private val objectMapper: ObjectMapper,
    @field:Lazy private val marketQuery: MarketQuery,
) : TradingCalendar {

    private val log = LoggerFactory.getLogger(TradingCalendarImpl::class.java)

    // The China calendar is static reference data, so it is parsed once on first use and kept for the
    // process lifetime rather than reloaded per query.
    private val cnSessions: Set<LocalDate> by lazy { loadCnSessions() }

    // Inferred overseas sessions keyed by region; short TTL because the source bars roll once a day.
    private val inferredSessions: Cache<MarketRegion, List<LocalDate>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(INFERRED_TTL_HOURS))
        .build()

    override fun isTradingDay(region: Region, date: LocalDate): Boolean {
        return when (MarketRegion.of(region)) {
            MarketRegion.CONTINUOUS -> true
            MarketRegion.CN -> date in cnSessions
            MarketRegion.US, MarketRegion.HK -> date in inferredSessionsFor(MarketRegion.of(region)).toSet()
        }
    }

    override fun lastTradingDay(region: Region, onOrBefore: LocalDate): LocalDate {
        return when (MarketRegion.of(region)) {
            MarketRegion.CONTINUOUS -> onOrBefore
            MarketRegion.CN -> cnSessions.filter { !it.isAfter(onOrBefore) }.maxOrNull() ?: onOrBefore
            MarketRegion.US, MarketRegion.HK -> {
                inferredSessionsFor(MarketRegion.of(region))
                    .filter { !it.isAfter(onOrBefore) }
                    .maxOrNull() ?: onOrBefore
            }
        }
    }

    private fun inferredSessionsFor(region: MarketRegion): List<LocalDate> {
        return inferredSessions.get(region) { loadInferredSessions(it) }
    }

    /**
     * Infers recent sessions for [region] from its representative index's daily bars. The lookback is
     * bounded so the inference covers the dates a UI or a trade check would reasonably ask about
     * without scanning the full history.
     */
    private fun loadInferredSessions(region: MarketRegion): List<LocalDate> {
        val repIndex = REPRESENTATIVE_INDEX[region] ?: return emptyList()
        return runCatching {
            marketQuery.dailyCandles(InstrumentId.parse(repIndex), INFERRED_LOOKBACK_BARS).map { it.date }
        }.getOrElse { cause ->
            log.warn("Failed to infer {} trading sessions from {}", region, repIndex, cause)
            emptyList()
        }
    }

    private fun loadCnSessions(): Set<LocalDate> {
        return runCatching {
            val resource = ClassPathResource(CN_CALENDAR_PATH)
            resource.inputStream.use { stream ->
                val raw: List<String> = objectMapper.readValue(stream, Array<String>::class.java).toList()
                raw.map { LocalDate.parse(it, COMPACT_DATE) }.toSortedSet()
            }
        }.getOrElse { cause ->
            log.error("Failed to load China trading calendar from {}", CN_CALENDAR_PATH, cause)
            emptySet()
        }
    }

    companion object {
        private const val CN_CALENDAR_PATH = "market/cn-trading-calendar.json"
        private val COMPACT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
        private const val INFERRED_TTL_HOURS = 6L
        private const val INFERRED_LOOKBACK_BARS = 120

        // A representative index per overseas region; its bars stand in for the market's sessions.
        private val REPRESENTATIVE_INDEX = mapOf(
            MarketRegion.US to "INDEX.US.NDX",
            MarketRegion.HK to "INDEX.HK.HSI",
        )
    }
}
