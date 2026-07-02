package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.collector.MarketSourceConfigKeys
import com.lamprism.stoxio.market.collector.macro.FredClient
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects US macroeconomic data from FRED (St. Louis Fed).
 *
 * Serves [MacroRegion.US] only. Each conceptual indicator maps to a FRED series id (the US-specific
 * mapping that the region-independent enum no longer carries): INTEREST_RATE is the Federal Funds
 * Rate, TREASURY_10Y the 10-year constant-maturity yield, and so on. The collector is key-gated and
 * stands down when no FRED key is configured or the overseas master switch is off, so an
 * unconfigured deployment simply skips US macro without error.
 *
 * PMI is intentionally absent: FRED has no reliable free PMI series, so US PMI is unsupported and the
 * registry skips it rather than returning a wrong series.
 *
 * @author RollW
 */
@Service
class FredMacroCollector(
    private val client: FredClient,
    private val objectMapper: ObjectMapper,
    private val configProvider: ConfigProvider,
) : MacroCollector {

    override val sourceName: String get() = "fred"

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean =
        region == MacroRegion.US && SERIES.containsKey(indicator) && isEnabled()

    override fun fetch(region: MacroRegion, indicator: MacroIndicator): List<MacroDataPoint> {
        val series = SERIES[indicator] ?: return emptyList()
        val apiKey = apiKey() ?: return emptyList()
        val body = client.getObservations(series.id, apiKey) ?: unavailable()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: unavailable()
        val observations = root.path("observations")
        if (!observations.isArray) {
            unavailable()
        }
        return MacroRecentWindow.filter(
            observations.mapNotNull { node -> parseObservation(node, indicator, series.unit) },
            indicator,
        )
    }

    private fun parseObservation(node: JsonNode, indicator: MacroIndicator, unit: String): MacroDataPoint? {
        val rawValue = node.path("value").asString("").trim()
        // FRED encodes a missing observation as ".".
        if (rawValue.isEmpty() || rawValue == MISSING_VALUE) {
            return null
        }
        val value = runCatching { BigDecimal(rawValue) }.getOrNull() ?: return null
        val date = runCatching { LocalDate.parse(node.path("date").asString("")) }.getOrNull() ?: return null
        return MacroDataPoint(
            indicator = indicator,
            region = MacroRegion.US,
            date = date,
            value = value,
            period = null,
            unit = unit,
        )
    }

    private fun isEnabled(): Boolean {
        return configProvider[MarketSourceConfigKeys.OVERSEAS_ENABLED, MarketSourceConfigKeys.DEFAULT_OVERSEAS_ENABLED] &&
                !apiKey().isNullOrBlank()
    }

    private fun apiKey(): String? {
        return configProvider[MarketSourceConfigKeys.FRED_API_KEY, MarketSourceConfigKeys.DEFAULT_BLANK]
            .takeIf { it.isNotBlank() }
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_MACRO_SOURCE_UNAVAILABLE)
    }

    /**
     * FRED series mapping for one indicator: the series id and the display unit.
     */
    private data class Series(
        val id: String,
        val unit: String,
    )

    companion object {
        private const val MISSING_VALUE = "."

        // INTEREST_RATE maps to the Federal Funds Rate; values are percent except GDP (USD billions)
        // and M2 (USD billions). No reliable free PMI series exists on FRED, so PMI is unmapped.
        private val SERIES: Map<MacroIndicator, Series> = mapOf(
            MacroIndicator.GDP to Series("GDP", "B USD"),
            MacroIndicator.CPI to Series("CPIAUCSL", "index"),
            MacroIndicator.PPI to Series("PPIACO", "index"),
            MacroIndicator.M2 to Series("M2SL", "B USD"),
            MacroIndicator.INTEREST_RATE to Series("FEDFUNDS", "%"),
            MacroIndicator.UNEMPLOYMENT to Series("UNRATE", "%"),
            MacroIndicator.TREASURY_10Y to Series("DGS10", "%"),
        )
    }
}
