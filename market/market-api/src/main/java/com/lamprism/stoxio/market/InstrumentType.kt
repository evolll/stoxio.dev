package com.lamprism.stoxio.market

/**
 * The asset class of a financial instrument — what KIND of thing it is, independent of which market
 * it trades in. The market is a separate orthogonal dimension, [Region], so a Chinese stock and a US
 * stock are both [STOCK] differing only by region, rather than two distinct enum values. This keeps
 * the type set from exploding combinatorially as markets are added, and lets every per-type rule be
 * stated once and refined by region where it matters.
 *
 * @author RollW
 */
enum class InstrumentType {
    STOCK,
    FUND,
    ETF,
    INDEX,
    BOND,
    FUTURES,
    CURRENCY,
    CRYPTO,
}
