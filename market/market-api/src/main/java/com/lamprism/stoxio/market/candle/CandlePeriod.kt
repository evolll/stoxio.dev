package com.lamprism.stoxio.market.candle

/**
 * Candle period identifiers matching the EastMoney push2 klt parameter.
 *
 * @author RollW
 */
enum class CandlePeriod(val klt: String, val label: String) {
    MIN_1("1", "1min"),
    MIN_5("5", "5min"),
    MIN_15("15", "15min"),
    MIN_30("30", "30min"),
    MIN_60("60", "1h"),
    DAILY("101", "1d"),
    WEEKLY("102", "1w"),
    MONTHLY("103", "1M"),
}
