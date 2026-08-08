package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.config.MarketSourceConfigKeys
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.LocalDate
import org.springframework.core.annotation.Order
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
 * PMI is intentionally absent: FRED has no reliable free PMI series, so US PMI is served by the Jin10
 * collector instead of being mapped to an unrelated FRED series.
 *
 * @author RollW
 */
@Service
@Order(10)
class FredMacroCollector(
    private val client: FredClient,
    private val objectMapper: ObjectMapper,
    private val configProvider: ConfigProvider,
) : MacroCollector {

    private val valueNormalizer = MacroValueNormalizer()

    override val sourceName: String get() = "fred"

    override fun indicators(region: MacroRegion): Set<MacroIndicator> {
        return if (region == MacroRegion.US) SERIES.keys else emptySet()
    }

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean =
        indicators(region).contains(indicator) && isEnabled()

    override fun fetch(
        region: MacroRegion,
        indicator: MacroIndicator,
        context: SourceRequestContext?,
    ): List<MacroDataPoint> {
        val series = SERIES[indicator] ?: return emptyList()
        val apiKey = apiKey() ?: return emptyList()
        val body = client.getObservations(series.id, apiKey, context) ?: unavailable()
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: unavailable()
        val observations = root.path("observations")
        if (!observations.isArray) {
            unavailable()
        }
        val parsed = observations.mapNotNull { node -> parseObservation(node, indicator, series) }
        val normalized = when (series.normalization) {
            Normalization.NONE -> parsed
            Normalization.ANNUAL_GDP -> AnnualGdpNormalizer.fromQuarterlyAnnualized(parsed)
            Normalization.YEAR_OVER_YEAR -> YearOverYearNormalizer.fromMonthlyLevels(parsed)
        }
        return MacroRecentWindow.filter(normalized, indicator)
    }

    private fun parseObservation(node: JsonNode, indicator: MacroIndicator, series: Series): MacroDataPoint? {
        val rawValue = node.path("value").asString("").trim()
        // FRED encodes a missing observation as ".".
        if (rawValue.isEmpty() || rawValue == MISSING_VALUE) {
            return null
        }
        val value = valueNormalizer.parse(rawValue, series.sourceUnit, series.targetUnit) ?: return null
        val date = runCatching { LocalDate.parse(node.path("date").asString("")) }.getOrNull() ?: return null
        return MacroDataPoint(
            indicator = indicator,
            region = MacroRegion.US,
            date = date,
            value = value,
            period = null,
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
     * FRED series mapping for one indicator: the series id, source unit, and numeric target.
     */
    private data class Series(
        val id: String,
        val sourceUnit: String,
        val targetUnit: String,
        val normalization: Normalization = Normalization.NONE,
    )

    private enum class Normalization {
        NONE,
        ANNUAL_GDP,
        YEAR_OVER_YEAR,
    }

    companion object {
        private const val MISSING_VALUE = "."

        // INTEREST_RATE maps to the Federal Funds Rate. PMI is supplied by Jin10 because FRED has
        // no reliable free series.
        private val SERIES: Map<MacroIndicator, Series> = mapOf(
            MacroIndicatorCatalog.GDP to Series("GDP", "B USD", "USD", Normalization.ANNUAL_GDP),
            MacroIndicatorCatalog.CPI to Series("CPIAUCNS", "index", "index", Normalization.YEAR_OVER_YEAR),
            MacroIndicatorCatalog.PPI to Series("PPIACO", "index", "index", Normalization.YEAR_OVER_YEAR),
            MacroIndicatorCatalog.RETAIL_SALES to Series(
                "MRTSSM44X72USN",
                "level",
                "level",
                Normalization.YEAR_OVER_YEAR,
            ),
            MacroIndicatorCatalog.INDUSTRIAL_PRODUCTION to Series(
                "INDPRO",
                "index",
                "index",
                Normalization.YEAR_OVER_YEAR,
            ),
            MacroIndicatorCatalog.M2 to Series("M2SL", "B USD", "USD"),
            MacroIndicatorCatalog.INTEREST_RATE to Series("FEDFUNDS", "%", "%"),
            MacroIndicatorCatalog.UNEMPLOYMENT to Series("UNRATE", "%", "%"),
            MacroIndicatorCatalog.PAYROLL_EMPLOYMENT to Series("PAYEMS", "thousand persons", "persons"),
            MacroIndicatorCatalog.INITIAL_UNEMPLOYMENT_CLAIMS to Series("ICSA", "thousand claims", "claims"),
            MacroIndicatorCatalog.CONSUMER_SENTIMENT to Series("UMCSENT", "index", "index"),
            MacroIndicatorCatalog.TREASURY_3M to Series("DGS3MO", "%", "%"),
            MacroIndicatorCatalog.TREASURY_1Y to Series("DGS1", "%", "%"),
            MacroIndicatorCatalog.TREASURY_3Y to Series("DGS3", "%", "%"),
            MacroIndicatorCatalog.TREASURY_10Y to Series("DGS10", "%", "%"),
        )
    }
}
