package com.lamprism.stoxio.portfolio

/**
 * Types of portfolio transactions. BUY creates lots; SELL consumes lots in FIFO order.
 */
enum class TransactionType {
    BUY,
    SELL,
}
