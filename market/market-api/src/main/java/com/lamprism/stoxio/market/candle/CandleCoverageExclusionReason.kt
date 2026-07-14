package com.lamprism.stoxio.market.candle

/**
 * Reason a requested date does not require a candle observation.
 *
 * @author RollW
 */
enum class CandleCoverageExclusionReason {
    NON_TRADING_DAY,
    NON_VALUATION_DAY,
    UPSTREAM_PENDING,
    NOT_LISTED_YET,
    SUSPENDED,
    AFTER_TERMINATION,
}
