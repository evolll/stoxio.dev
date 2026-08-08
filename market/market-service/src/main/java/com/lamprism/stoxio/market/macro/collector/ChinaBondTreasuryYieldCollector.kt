package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Collects standard-tenor CNY government yields from ChinaBond.
 *
 * @author RollW
 */
@Component
class ChinaBondTreasuryYieldCollector(
    private val client: ChinaBondTreasuryYieldClient,
    private val clock: Clock,
) : MacroCollector {

    private val parser = ChinaBondTreasuryYieldParser()

    override val sourceName: String = SOURCE_NAME

    override fun indicators(region: MacroRegion): Set<MacroIndicator> {
        return if (region == MacroRegion.CN) YIELD_SELECTORS.keys else emptySet()
    }

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean {
        return indicators(region).contains(indicator)
    }

    override fun fetch(
        region: MacroRegion,
        indicator: MacroIndicator,
        context: SourceRequestContext?,
    ): List<MacroDataPoint> {
        val selector = YIELD_SELECTORS[indicator] ?: return emptyList()
        val today = LocalDate.now(clock.withZone(MarketRegion.CN.zoneId))
        val curves = client.history(MacroRecentWindow.earliestDate(indicator, today), today, context)
            .flatMap(parser::parse)
            .distinctBy(ChinaBondTreasuryYieldCurve::date)
        val points = curves.map { curve ->
            MacroDataPoint(
                indicator = indicator,
                region = MacroRegion.CN,
                date = curve.date,
                value = selector.value(curve),
                period = selector.label,
            )
        }
        return MacroRecentWindow.filter(points, indicator)
    }

    private data class YieldSelector(
        val label: String,
        val value: (ChinaBondTreasuryYieldCurve) -> BigDecimal,
    )

    companion object {
        private const val SOURCE_NAME = "chinabond"
        private const val PERCENT_UNIT = "%"
        private val YIELD_SELECTORS = mapOf(
            MacroIndicatorCatalog.TREASURY_3M to YieldSelector("3M", ChinaBondTreasuryYieldCurve::threeMonthPercent),
            MacroIndicatorCatalog.TREASURY_1Y to YieldSelector("1Y", ChinaBondTreasuryYieldCurve::oneYearPercent),
            MacroIndicatorCatalog.TREASURY_3Y to YieldSelector("3Y", ChinaBondTreasuryYieldCurve::threeYearPercent),
            MacroIndicatorCatalog.TREASURY_10Y to YieldSelector("10Y", ChinaBondTreasuryYieldCurve::tenYearPercent),
        )
    }
}
