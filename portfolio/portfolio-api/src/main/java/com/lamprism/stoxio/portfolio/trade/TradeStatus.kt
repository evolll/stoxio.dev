package com.lamprism.stoxio.portfolio.trade

/**
 * Lifecycle state of a trade record.
 *
 * @author RollW
 */
enum class TradeStatus {
    PENDING_PRICE,
    PENDING_FX,
    SETTLED,
    CANCELLED,
}
