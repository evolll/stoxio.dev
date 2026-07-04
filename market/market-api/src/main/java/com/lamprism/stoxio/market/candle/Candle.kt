package com.lamprism.stoxio.market.candle

import com.lamprism.stoxio.common.Money
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * A single OHLCV bar. Price fields use [Money]. [volume] stays Long.
 *
 * @author RollW
 */
data class Candle(
    val barAt: OffsetDateTime,
    val open: Money,
    val high: Money,
    val low: Money,
    val close: Money,
    val volume: Long,
    val period: CandlePeriod = CandlePeriod.DAILY,
) {
    val date: LocalDate get() = barAt.toLocalDate()

    constructor(
        date: LocalDate,
        open: Money,
        high: Money,
        low: Money,
        close: Money,
        volume: Long,
    ) : this(date.atStartOfDay().atOffset(ZoneOffset.UTC), open, high, low, close, volume)
}
