package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandlePeriod
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * @author RollW
 */
data class CandleView(
    val date: LocalDate,
    val barAt: OffsetDateTime,
    val period: CandlePeriod,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long,
    val currency: String,
) {
    companion object {

        @JvmStatic
        fun from(candle: Candle): CandleView = CandleView(
            date = candle.date,
            barAt = candle.barAt,
            period = candle.period,
            open = candle.open.amount.toDouble(),
            high = candle.high.amount.toDouble(),
            low = candle.low.amount.toDouble(),
            close = candle.close.amount.toDouble(),
            volume = candle.volume,
            currency = candle.close.currency,
        )
    }
}
