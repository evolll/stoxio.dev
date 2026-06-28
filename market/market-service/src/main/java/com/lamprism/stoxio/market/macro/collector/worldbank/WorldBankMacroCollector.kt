package com.lamprism.stoxio.market.macro.collector.worldbank

import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.macro.worldbank.WorldBankClient
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Fallback macro collector backed by the World Bank Indicators API.
 *
 * @author RollW
 */
@Service
@Order(90)
class WorldBankMacroCollector(
    private val client: WorldBankClient,
    private val objectMapper: ObjectMapper,
    private val configProvider: ConfigProvider,
) : MacroCollector {

    override val sourceName: String get() = "worldbank"

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean {
        return isEnabled() && COUNTRY_CODES.containsKey(region) && SERIES.containsKey(indicator)
    }

    override fun fetch(region: MacroRegion, indicator: MacroIndicator): List<MacroDataPoint> {
        val countryCode = COUNTRY_CODES[region] ?: return emptyList()
        val series = SERIES[indicator] ?: return emptyList()
        val currentYear = LocalDate.now().year
        val startYear = MacroRecentWindow.earliestDate(indicator).year
        val body = client.getIndicator(countryCode, series.id, startYear, currentYear) ?: return emptyList()
        return MacroRecentWindow.filter(parse(body, region, indicator, series.unit), indicator)
    }

    private fun parse(
        body: String,
        region: MacroRegion,
        indicator: MacroIndicator,
        unit: String,
    ): List<MacroDataPoint> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        if (!root.isArray || root.size() < RESPONSE_DATA_INDEX + 1) {
            return emptyList()
        }
        val rows = root.path(RESPONSE_DATA_INDEX)
        if (!rows.isArray) {
            return emptyList()
        }
        return rows.mapNotNull { node -> parseRow(node, region, indicator, unit) }
    }

    private fun parseRow(
        node: JsonNode,
        region: MacroRegion,
        indicator: MacroIndicator,
        unit: String,
    ): MacroDataPoint? {
        val valueNode = node.path("value")
        if (!valueNode.isNumber) {
            return null
        }
        val year = node.path("date").asString("").toIntOrNull() ?: return null
        return MacroDataPoint(
            indicator = indicator,
            region = region,
            date = LocalDate.of(year, 12, 31),
            value = valueNode.decimalValue(),
            period = year.toString(),
            unit = unit,
        )
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private data class Series(
        val id: String,
        val unit: String,
    )

    companion object {
        private const val RESPONSE_DATA_INDEX = 1

        private val COUNTRY_CODES = mapOf(
            MacroRegion.CN to "CN",
            MacroRegion.US to "US",
        )

        private val SERIES = mapOf(
            MacroIndicator.GDP to Series("NY.GDP.MKTP.CD", "USD"),
            MacroIndicator.CPI to Series("FP.CPI.TOTL", "index"),
            MacroIndicator.UNEMPLOYMENT to Series("SL.UEM.TOTL.ZS", "%"),
        )
    }
}
