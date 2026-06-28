package com.lamprism.stoxio.portfolio.trade

/**
 * Source of the price snapshot stored on a trade.
 *
 * @author RollW
 */
enum class TradePriceSource {
    MANUAL,
    INTRADAY,
    MARKET_CLOSE,
    NEXT_REGULAR_SESSION,
    FUND_NAV,
    ESTIMATED,
}
