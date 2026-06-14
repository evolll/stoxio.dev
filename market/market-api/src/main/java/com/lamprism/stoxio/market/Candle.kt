package com.lamprism.stoxio.market

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * A single daily OHLCV bar. Price fields use [Money]. [volume] stays Long.
 *
 * @author RollW
 */
data class Candle(
    val date: LocalDate,
    val open: Money,
    val high: Money,
    val low: Money,
    val close: Money,
    val volume: Long,
)
