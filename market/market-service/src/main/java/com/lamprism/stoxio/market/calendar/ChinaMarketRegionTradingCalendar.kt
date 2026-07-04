package com.lamprism.stoxio.market.calendar

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import org.slf4j.LoggerFactory
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Static packaged trading calendar for mainland China sessions.
 *
 * @author RollW
 */
@Component
class ChinaMarketRegionTradingCalendar(
    private val objectMapper: ObjectMapper,
) : MarketRegionTradingCalendar {

    private val log = LoggerFactory.getLogger(ChinaMarketRegionTradingCalendar::class.java)
    private val sessions: Set<LocalDate> by lazy { loadSessions() }

    override fun supports(region: MarketRegion): Boolean =
        region == MarketRegion.CN

    override fun isTradingDay(region: MarketRegion, date: LocalDate): Boolean =
        date in sessions

    override fun lastTradingDay(region: MarketRegion, onOrBefore: LocalDate): LocalDate =
        sessions.filter { !it.isAfter(onOrBefore) }.maxOrNull() ?: onOrBefore

    private fun loadSessions(): Set<LocalDate> {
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
    }
}
