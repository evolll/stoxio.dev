package com.lamprism.stoxio.market.macro.policy

import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.persistence.MacroDataEntity
import java.time.Clock
import org.springframework.stereotype.Component

/**
 * Matches remote refresh cadence to each indicator's publication frequency.
 *
 * @author RollW
 */
@Component
class MacroRefreshPolicy(
    private val clock: Clock,
    private val dailyTradingStrategy: DailyTradingMacroRefreshStrategy,
    private val weeklyStrategy: WeeklyMacroRefreshStrategy,
    private val monthlyStrategy: MonthlyMacroRefreshStrategy,
    private val annualStrategy: AnnualMacroRefreshStrategy,
) {

    fun shouldRefresh(indicator: MacroIndicator, latest: MacroDataEntity?): Boolean {
        return strategyFor(indicator).shouldRefresh(latest?.updatedAt, clock.instant())
    }

    private fun strategyFor(indicator: MacroIndicator): MacroRefreshStrategy = when {
        indicator == MacroIndicatorCatalog.GDP -> annualStrategy
        indicator == MacroIndicatorCatalog.INITIAL_UNEMPLOYMENT_CLAIMS -> weeklyStrategy
        indicator in TREASURY_INDICATORS -> dailyTradingStrategy
        else -> monthlyStrategy
    }

    private val TREASURY_INDICATORS: Set<MacroIndicator> = setOf(
        MacroIndicatorCatalog.TREASURY_3M,
        MacroIndicatorCatalog.TREASURY_1Y,
        MacroIndicatorCatalog.TREASURY_3Y,
        MacroIndicatorCatalog.TREASURY_10Y,
    )
}
