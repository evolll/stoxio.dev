package com.lamprism.stoxio.portfolio.transaction

/**
 * Types of portfolio transactions. BUY creates lots; SELL consumes lots in FIFO order.
 *
 * @author RollW
 */
enum class TransactionType {
    BUY,
    SELL,
}
