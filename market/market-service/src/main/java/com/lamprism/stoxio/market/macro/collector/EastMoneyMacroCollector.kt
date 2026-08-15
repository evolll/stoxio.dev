package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects Chinese macroeconomic data from EastMoney's datacenter API.
 *
 * Serves [MacroRegion.CN] only. The China-specific mapping that used to live on the indicator enum —
 * the EastMoney report name, the value column to read, and the conversion units lives here as an
 * internal table, since it is meaningful only to this source. Indicators with no EastMoney mapping
 * (for example the US-only TREASURY_10Y/UNEMPLOYMENT) are simply unsupported.
 *
 * The collector is a pure fetcher: it returns data points and never persists, so the scheduler owns
 * storage. Mirrors the PriceDataCollector/NewsCollector seam.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyMacroCollector(
    private val client: EastMoneyMacroClient,
    objectMapper: ObjectMapper,
) : MacroCollector {

    private val parser = EastMoneyMacroParser(objectMapper)

    override val sourceName: String get() = "eastmoney-macro"

    override fun indicators(region: MacroRegion): Set<MacroIndicator> {
        return if (region == MacroRegion.CN) REPORTS.keys else emptySet()
    }

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean =
        indicators(region).contains(indicator)

    override fun fetch(
        region: MacroRegion,
        indicator: MacroIndicator,
        context: SourceRequestContext?,
    ): List<MacroDataPoint> {
        val report = REPORTS[indicator] ?: return emptyList()
        val body = runCatching { client.getReport(report.reportName, PAGE_SIZE, 1, context) }
            .getOrElse { cause ->
                throw StoxioException(MarketErrorCode.ERROR_MACRO_SOURCE_UNAVAILABLE, cause)
            }
        val parsed = parser.parse(body, indicator, report.valueColumn, report.sourceUnit, report.targetUnit)
        val normalized = if (indicator == MacroIndicatorCatalog.GDP) {
            AnnualGdpNormalizer.fromCumulativeQuarterly(parsed)
        } else {
            parsed
        }
        return MacroRecentWindow.filter(normalized, indicator)
    }

    /**
     * EastMoney-specific mapping for one indicator: the datacenter report identifier, the value
     * column, and the source and target conversion units.
     */
    private data class Report(
        val reportName: String,
        val valueColumn: String,
        val sourceUnit: String,
        val targetUnit: String,
    )

    companion object {
        private const val PAGE_SIZE = 50
        private const val CNY_UNIT = "CNY"
        private const val HUNDRED_MILLION_CNY_UNIT = "亿元"
        private const val PERCENT_UNIT = "%"
        private const val INDEX_UNIT = "index"

        // INTEREST_RATE maps to China's Loan Prime Rate; PMI and the others use their EastMoney report.
        private val REPORTS: Map<MacroIndicator, Report> = mapOf(
            MacroIndicatorCatalog.GDP to Report(
                "RPT_ECONOMY_GDP",
                "DOMESTICL_PRODUCT_BASE",
                HUNDRED_MILLION_CNY_UNIT,
                CNY_UNIT,
            ),
            MacroIndicatorCatalog.CPI to Report("RPT_ECONOMY_CPI", "NATIONAL_SAME", PERCENT_UNIT, PERCENT_UNIT),
            MacroIndicatorCatalog.PPI to Report("RPT_ECONOMY_PPI", "NATIONAL_SAME", PERCENT_UNIT, PERCENT_UNIT),
            MacroIndicatorCatalog.PMI to Report("RPT_ECONOMY_PMI", "MAKE_INDEX", INDEX_UNIT, INDEX_UNIT),
            MacroIndicatorCatalog.RETAIL_SALES to Report(
                "RPT_ECONOMY_TOTAL_RETAIL",
                "RETAIL_TOTAL_SAME",
                PERCENT_UNIT,
                PERCENT_UNIT,
            ),
            MacroIndicatorCatalog.M2 to Report("RPT_ECONOMY_M2", "CURRENT_AMOUNT", HUNDRED_MILLION_CNY_UNIT, CNY_UNIT),
            MacroIndicatorCatalog.NEW_LOANS to Report(
                "RPT_ECONOMY_RMB_LOAN",
                "RMB_LOAN",
                HUNDRED_MILLION_CNY_UNIT,
                CNY_UNIT,
            ),
            MacroIndicatorCatalog.RESERVE_REQUIREMENT_RATIO to Report(
                "RPT_ECONOMY_DEPOSIT_RESERVE",
                "INTEREST_RATE_BA",
                PERCENT_UNIT,
                PERCENT_UNIT,
            ),
            MacroIndicatorCatalog.INTEREST_RATE to Report(
                "RPT_ECONOMY_LPR",
                "LOANPrime_RATE",
                PERCENT_UNIT,
                PERCENT_UNIT
            ),
        )
    }
}
