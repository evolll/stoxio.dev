package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.collector.macro.EastMoneyMacroClient
import com.lamprism.stoxio.market.collector.macro.EastMoneyMacroParser
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import org.springframework.stereotype.Service

/**
 * Collects Chinese macroeconomic data from EastMoney's datacenter API.
 *
 * Serves [MacroRegion.CN] only. The China-specific mapping that used to live on the indicator enum —
 * the EastMoney report name, the value column to read, and the display unit — lives here as an
 * internal table, since it is meaningful only to this source. Indicators with no EastMoney mapping
 * (for example the US-only TREASURY_10Y/UNEMPLOYMENT) are simply unsupported.
 *
 * The collector is a pure fetcher: it returns data points and never persists, so the scheduler owns
 * storage. Mirrors the MarketDataCollector/NewsCollector seam.
 *
 * @author RollW
 */
@Service
class EastMoneyMacroCollector(
    private val client: EastMoneyMacroClient,
    private val parser: EastMoneyMacroParser,
) : MacroCollector {

    override val sourceName: String get() = "eastmoney"

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean =
        region == MacroRegion.CN && REPORTS.containsKey(indicator)

    override fun fetch(region: MacroRegion, indicator: MacroIndicator): List<MacroDataPoint> {
        val report = REPORTS[indicator] ?: return emptyList()
        val body = runCatching { client.getReport(report.reportName, PAGE_SIZE, 1) }
            .getOrElse { cause ->
                throw StoxioException(MarketErrorCode.ERROR_MACRO_SOURCE_UNAVAILABLE, cause)
            }
        return MacroRecentWindow.filter(parser.parse(body, indicator, report.valueColumn, report.unit), indicator)
    }

    /**
     * EastMoney-specific mapping for one indicator: the datacenter report identifier, the column that
     * carries the primary value, and the display unit.
     */
    private data class Report(
        val reportName: String,
        val valueColumn: String,
        val unit: String,
    )

    companion object {
        private const val PAGE_SIZE = 50

        // INTEREST_RATE maps to China's Loan Prime Rate; PMI and the others use their EastMoney report.
        private val REPORTS: Map<MacroIndicator, Report> = mapOf(
            MacroIndicator.GDP to Report("RPT_ECONOMY_GDP", "DOMESTICL_PRODUCT_BASE", "亿元"),
            MacroIndicator.CPI to Report("RPT_ECONOMY_CPI", "NATIONAL_SAME", "%"),
            MacroIndicator.PPI to Report("RPT_ECONOMY_PPI", "NATIONAL_SAME", "%"),
            MacroIndicator.PMI to Report("RPT_ECONOMY_PMI", "NATIONAL_SAME", "%"),
            MacroIndicator.M2 to Report("RPT_ECONOMY_M2", "CURRENT_AMOUNT", "亿元"),
            MacroIndicator.INTEREST_RATE to Report("RPT_ECONOMY_LPR", "LOANPrime_RATE", "%"),
        )
    }
}
