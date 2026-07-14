package com.lamprism.stoxio.market.candle

/**
 * Adjustment basis of a stored or fetched candle series.
 *
 * @author RollW
 */
enum class CandleAdjustmentBasis {
    FORWARD_ADJUSTED,
    RAW,
    UNIT_NAV,
    TOTAL_RETURN,
}
