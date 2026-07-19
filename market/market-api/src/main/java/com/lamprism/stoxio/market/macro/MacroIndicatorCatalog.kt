package com.lamprism.stoxio.market.macro

/**
 * Standard indicator codes currently exposed by the product.
 *
 * This is a catalog rather than the domain type. New concepts can be introduced as [MacroIndicator]
 * values without changing a shared enum.
 *
 * @author RollW
 */
object MacroIndicatorCatalog {

    val GDP = MacroIndicator.of("GDP")
    val CPI = MacroIndicator.of("CPI")
    val PPI = MacroIndicator.of("PPI")
    val PMI = MacroIndicator.of("PMI")
    val RETAIL_SALES = MacroIndicator.of("RETAIL_SALES")
    val INDUSTRIAL_PRODUCTION = MacroIndicator.of("INDUSTRIAL_PRODUCTION")
    val TRADE_BALANCE = MacroIndicator.of("TRADE_BALANCE")
    val FX_RESERVES = MacroIndicator.of("FX_RESERVES")
    val NEW_LOANS = MacroIndicator.of("NEW_LOANS")
    val RESERVE_REQUIREMENT_RATIO = MacroIndicator.of("RESERVE_REQUIREMENT_RATIO")
    val M2 = MacroIndicator.of("M2")
    val INTEREST_RATE = MacroIndicator.of("INTEREST_RATE")
    val UNEMPLOYMENT = MacroIndicator.of("UNEMPLOYMENT")
    val PAYROLL_EMPLOYMENT = MacroIndicator.of("PAYROLL_EMPLOYMENT")
    val INITIAL_UNEMPLOYMENT_CLAIMS = MacroIndicator.of("INITIAL_UNEMPLOYMENT_CLAIMS")
    val CONSUMER_SENTIMENT = MacroIndicator.of("CONSUMER_SENTIMENT")
    val TREASURY_3M = MacroIndicator.of("TREASURY_3M")
    val TREASURY_1Y = MacroIndicator.of("TREASURY_1Y")
    val TREASURY_3Y = MacroIndicator.of("TREASURY_3Y")
    val TREASURY_10Y = MacroIndicator.of("TREASURY_10Y")

    val known: List<MacroIndicator> = listOf(
        GDP,
        CPI,
        PPI,
        PMI,
        RETAIL_SALES,
        INDUSTRIAL_PRODUCTION,
        TRADE_BALANCE,
        FX_RESERVES,
        NEW_LOANS,
        RESERVE_REQUIREMENT_RATIO,
        M2,
        INTEREST_RATE,
        UNEMPLOYMENT,
        PAYROLL_EMPLOYMENT,
        INITIAL_UNEMPLOYMENT_CLAIMS,
        CONSUMER_SENTIMENT,
        TREASURY_3M,
        TREASURY_1Y,
        TREASURY_3Y,
        TREASURY_10Y,
    )

    fun parseKnown(raw: String): MacroIndicator? {
        val candidate = MacroIndicator.parse(raw) ?: return null
        return known.firstOrNull { indicator -> indicator == candidate }
    }
}
