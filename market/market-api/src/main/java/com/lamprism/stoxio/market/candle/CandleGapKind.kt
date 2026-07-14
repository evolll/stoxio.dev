package com.lamprism.stoxio.market.candle

/**
 * Position of a missing candle segment within an expected observation window.
 *
 * @author RollW
 */
enum class CandleGapKind {
    HEAD,
    INTERNAL,
    TAIL,
    FULL,
}
