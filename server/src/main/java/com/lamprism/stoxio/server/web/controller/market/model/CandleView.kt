package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.Candle
import java.time.LocalDate

/**
 * @author RollW
 */
data class CandleView(
    val date: LocalDate,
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
            open = candle.open.amount.toDouble(),
            high = candle.high.amount.toDouble(),
            low = candle.low.amount.toDouble(),
            close = candle.close.amount.toDouble(),
            volume = candle.volume,
            currency = candle.close.currency,
        )
    }
}
