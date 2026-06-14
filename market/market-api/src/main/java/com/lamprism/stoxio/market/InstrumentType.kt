package com.lamprism.stoxio.market

/**
 * All supported financial instrument types. Each type determines which collector handles it
 * and what metadata fields are relevant.
 *
 * @author RollW
 */
enum class InstrumentType {
    STOCK_CN,
    STOCK_US,
    STOCK_HK,
    FUND,
    ETF,
    INDEX,
    BOND,
    FUTURES,
    FUTURES_GLOBAL,
    CURRENCY,
    CRYPTO,
}
