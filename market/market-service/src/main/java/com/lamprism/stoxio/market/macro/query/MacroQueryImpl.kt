package com.lamprism.stoxio.market.macro.query

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroQuery
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import org.springframework.stereotype.Service

/**
 * Read-side macro-economic data API backed by persisted data.
 *
 * @author RollW
 */
@Service
class MacroQueryImpl(
    private val macroDataRepository: MacroDataRepository,
) : MacroQuery {

    override fun latestValue(region: MacroRegion, indicator: MacroIndicator): MacroDataPoint? =
        macroDataRepository.latestByIndicator(region, indicator)?.toMacroDataPoint()

    override fun history(region: MacroRegion, indicator: MacroIndicator, limit: Int): List<MacroDataPoint> =
        macroDataRepository.historyByIndicator(region, indicator, limit).map { it.toMacroDataPoint() }

    override fun allLatest(region: MacroRegion): List<MacroDataPoint> =
        MacroIndicator.entries.mapNotNull { indicator ->
            macroDataRepository.latestByIndicator(region, indicator)?.toMacroDataPoint()
        }
}
