package com.lamprism.stoxio.market.macro

/**
 * Region-independent macroeconomic indicators.
 *
 * The enum carries only the concept, not any source-specific mapping: how an indicator maps to an
 * upstream report or series differs per region (EastMoney report names for China, FRED series ids
 * for the United States), so that mapping lives in each region's collector rather than here. This
 * keeps the indicator set shared across regions, so the same [GDP] or [CPI] can be queried for any
 * [MacroRegion].
 *
 * [INTEREST_RATE] is the region's headline policy rate — the Loan Prime Rate in China, the Federal
 * Funds Rate in the United States. Not every region serves every indicator (for example the US
 * collector does not provide PMI); the collector advertises which pairs it supports.
 *
 * @author RollW
 */
enum class MacroIndicator(val displayName: String) {
    GDP("国内生产总值"),
    CPI("居民消费价格指数"),
    PPI("工业生产者出厂价格指数"),
    PMI("采购经理指数"),
    M2("货币供应量"),
    INTEREST_RATE("基准利率"),
    UNEMPLOYMENT("失业率"),
    TREASURY_3M("3个月期国债收益率"),
    TREASURY_1Y("1年期国债收益率"),
    TREASURY_3Y("3年期国债收益率"),
    TREASURY_10Y("10年期国债收益率"),
}
