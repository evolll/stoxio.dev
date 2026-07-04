package com.lamprism.stoxio.market.browse

import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Stored macro data point exposed through the admin browsing boundary.
 *
 * @author RollW
 */
data class CollectedMacroData(
    val indicator: MacroIndicator,
    val region: MacroRegion,
    val value: BigDecimal,
    val dataDate: LocalDate,
)
