package com.lamprism.stoxio.market.macro

/**
 * The economic regions macro-economic data is collected and served for.
 *
 * Each region is backed by its own upstream source (China by EastMoney, the United States by FRED)
 * and the same conceptual indicator can exist in more than one region, so region is a first-class
 * dimension alongside [MacroIndicator] rather than being folded into the indicator name.
 *
 * @author RollW
 */
enum class MacroRegion {
    CN,
    US,
}
