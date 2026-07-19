package com.lamprism.stoxio.market.macro

/**
 * The economic regions macroeconomic data is collected and served for.
 *
 * Each region can be backed by multiple upstream sources (China by EastMoney/ChinaBond/Jin10, the
 * United States by FRED/World Bank/Jin10), and the same conceptual indicator can exist in more than
 * one region, so region is a first-class dimension alongside [MacroIndicator] rather than being
 * folded into the indicator name.
 *
 * @author RollW
 */
enum class MacroRegion {
    CN,
    US,
}
