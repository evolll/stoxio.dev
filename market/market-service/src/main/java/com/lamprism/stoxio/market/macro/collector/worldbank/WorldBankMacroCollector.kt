package com.lamprism.stoxio.market.macro.collector.worldbank

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.collector.MacroValueNormalizer
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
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
    private val clock: Clock,
) : MacroCollector {

    private val valueNormalizer = MacroValueNormalizer()

    override val sourceName: String get() = "worldbank"

    override fun indicators(region: MacroRegion): Set<MacroIndicator> {
        return SUPPORTED_INDICATORS[region] ?: emptySet()
    }

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean {
        return isEnabled() && indicators(region).contains(indicator)
    }

    override fun fetch(
        region: MacroRegion,
        indicator: MacroIndicator,
        context: SourceRequestContext?,
    ): List<MacroDataPoint> {
        val countryCode = COUNTRY_CODES[region] ?: return emptyList()
        val series = SERIES[region]?.get(indicator) ?: return emptyList()
        val today = LocalDate.now(clock.withZone(ZoneOffset.UTC))
        val currentYear = today.year
        val startYear = MacroRecentWindow.earliestDate(indicator, today).year
        val body = client.getIndicator(countryCode, series.id, startYear, currentYear, context) ?: unavailable()
        return MacroRecentWindow.filter(parse(body, region, indicator, series), indicator)
    }

    private fun parse(
        body: ByteArray,
        region: MacroRegion,
        indicator: MacroIndicator,
        series: Series,
    ): List<MacroDataPoint> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: unavailable()
        if (!root.isArray || root.size() < RESPONSE_DATA_INDEX + 1) {
            unavailable()
        }
        val rows = root.path(RESPONSE_DATA_INDEX)
        if (!rows.isArray) {
            unavailable()
        }
        return rows.mapNotNull { node -> parseRow(node, region, indicator, series) }
    }

    private fun parseRow(
        node: JsonNode,
        region: MacroRegion,
        indicator: MacroIndicator,
        series: Series,
    ): MacroDataPoint? {
        val valueNode = node.path("value")
        if (!valueNode.isNumber) {
            return null
        }
        val year = node.path("date").asString("").toIntOrNull() ?: return null
        val value = valueNormalizer.normalize(valueNode.decimalValue(), series.sourceUnit, series.targetUnit)
            ?: return null
        return MacroDataPoint(
            indicator = indicator,
            region = region,
            date = LocalDate.of(year, 12, 31),
            value = value,
            period = year.toString(),
        )
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED]
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_MACRO_SOURCE_UNAVAILABLE)
    }

    private data class Series(
        val id: String,
        val sourceUnit: String,
        val targetUnit: String,
    )

    companion object {
        private const val RESPONSE_DATA_INDEX = 1

        private val COUNTRY_CODES = mapOf(
            MacroRegion.CN to "CN",
            MacroRegion.US to "US",
        )

        private val SERIES = mapOf(
            MacroRegion.CN to mapOf(
                MacroIndicatorCatalog.GDP to Series("NY.GDP.MKTP.CN", "CNY", "CNY"),
            ),
            MacroRegion.US to mapOf(
                MacroIndicatorCatalog.GDP to Series("NY.GDP.MKTP.CN", "USD", "USD"),
            ),
        )

        private val SUPPORTED_INDICATORS = mapOf(
            MacroRegion.CN to SERIES.getValue(MacroRegion.CN).keys,
            MacroRegion.US to SERIES.getValue(MacroRegion.US).keys,
        )
    }
}
