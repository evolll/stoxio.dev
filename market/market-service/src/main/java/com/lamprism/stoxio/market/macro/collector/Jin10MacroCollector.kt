package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import java.time.Clock
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects macro indicators exposed by the paged Jin10 feed used by AKShare.
 *
 * This source is deliberately limited to indicators that are not already covered by a more
 * authoritative project collector. A new page is requested only while the recent macro window
 * still needs older observations.
 *
 * @author RollW
 */
@Service
@Order(40)
class Jin10MacroCollector(
    private val client: Jin10MacroClient,
    objectMapper: ObjectMapper,
    private val clock: Clock,
) : MacroCollector {

    private val parser = Jin10MacroParser(objectMapper)

    override val sourceName: String = SOURCE_NAME

    override fun indicators(region: MacroRegion): Set<MacroIndicator> {
        return SERIES.keys
            .filter { key -> key.first == region }
            .map { key -> key.second }
            .toSet()
    }

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean {
        return indicators(region).contains(indicator)
    }

    override fun fetch(region: MacroRegion, indicator: MacroIndicator): List<MacroDataPoint> {
        val series = SERIES[region to indicator] ?: return emptyList()
        val today = LocalDate.now(clock)
        val earliestDate = MacroRecentWindow.earliestDate(indicator, today)
        val observations = fetchObservations(series.attributeId, earliestDate)
        return MacroRecentWindow.filter(
            observations
                .distinctBy(Jin10MacroParser.Observation::date)
                .map { observation ->
                    MacroDataPoint(
                        indicator = indicator,
                        region = region,
                        date = observation.date,
                        value = observation.value,
                        unit = series.unit,
                    )
                },
            indicator,
        )
    }

    private fun fetchObservations(attributeId: String, earliestDate: LocalDate): List<Jin10MacroParser.Observation> {
        val observations = mutableListOf<Jin10MacroParser.Observation>()
        var maxDate: LocalDate? = null

        repeat(MAX_PAGE_REQUESTS) {
            val page = parser.parse(client.getPage(attributeId, maxDate))
            if (!page.valid) {
                throw StoxioException(MarketErrorCode.ERROR_MACRO_SOURCE_UNAVAILABLE)
            }
            if (page.observations.isEmpty()) {
                return observations
            }
            observations += page.observations
            val oldestDate = page.observations.minOf { observation -> observation.date }
            if (!oldestDate.isAfter(earliestDate)) {
                return observations
            }
            maxDate = oldestDate.minusDays(1)
        }
        return observations
    }

    private data class Series(
        val attributeId: String,
        val unit: String,
    )

    companion object {
        private const val SOURCE_NAME = "jin10"
        private const val PERCENT_UNIT = "%"
        private const val USD_HUNDRED_MILLION_UNIT = "亿美元"
        private const val MAX_PAGE_REQUESTS = 8

        private val SERIES = mapOf(
            (MacroRegion.US to MacroIndicatorCatalog.PMI) to Series("74", PERCENT_UNIT),
            (MacroRegion.US to MacroIndicatorCatalog.RETAIL_SALES) to Series("39", PERCENT_UNIT),
            (MacroRegion.US to MacroIndicatorCatalog.INDUSTRIAL_PRODUCTION) to Series("20", PERCENT_UNIT),
            (MacroRegion.US to MacroIndicatorCatalog.TRADE_BALANCE) to Series("42", USD_HUNDRED_MILLION_UNIT),
            (MacroRegion.US to MacroIndicatorCatalog.PAYROLL_EMPLOYMENT) to Series("33", "万人"),
            (MacroRegion.US to MacroIndicatorCatalog.INITIAL_UNEMPLOYMENT_CLAIMS) to Series("44", "万人"),
            (MacroRegion.US to MacroIndicatorCatalog.CONSUMER_SENTIMENT) to Series("50", "index"),
            (MacroRegion.CN to MacroIndicatorCatalog.INDUSTRIAL_PRODUCTION) to Series("58", PERCENT_UNIT),
            (MacroRegion.CN to MacroIndicatorCatalog.TRADE_BALANCE) to Series("61", USD_HUNDRED_MILLION_UNIT),
            (MacroRegion.CN to MacroIndicatorCatalog.FX_RESERVES) to Series("76", USD_HUNDRED_MILLION_UNIT),
        )
    }
}
