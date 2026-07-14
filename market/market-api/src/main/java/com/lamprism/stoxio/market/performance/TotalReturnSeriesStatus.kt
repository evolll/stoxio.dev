package com.lamprism.stoxio.market.performance

/**
 * Availability state for one persisted total-return input series.
 *
 * @author RollW
 */
enum class TotalReturnSeriesStatus {
    AVAILABLE,
    INSUFFICIENT_DATA,
    INVALID_PRICE,
    CURRENCY_MISMATCH,
    SOURCE_UNAVAILABLE,
}
