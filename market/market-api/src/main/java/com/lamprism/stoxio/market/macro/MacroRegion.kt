package com.lamprism.stoxio.market.macro

/**
 * The economic regions macroeconomic data is collected and served for.
 *
 * The same conceptual indicator can exist in more than one region, so region is a first-class
 * dimension alongside [MacroIndicator] rather than being folded into the indicator name.
 *
 * @author RollW
 */
enum class MacroRegion {
    CN,
    US,
}
