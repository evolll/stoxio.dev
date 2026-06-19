package com.lamprism.stoxio.market

/**
 * The market region an instrument trades in — the orthogonal companion to [InstrumentType]. Together
 * they form the canonical id "TYPE.REGION.code" (for example STOCK.US.AAPL), so the same asset class
 * can span markets without inflating the type enum.
 *
 * [GLOBAL] covers instruments that have no national market: foreign exchange, crypto, and
 * international (cross-market) futures. It is the region segment for those ids (CURRENCY.GLOBAL.USD-CNY)
 * and maps to a continuous trading session in the calendar layer.
 *
 * @author RollW
 */
enum class Region {
    CN,
    US,
    HK,
    GLOBAL,
}
