package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.candle.DailyChange
import java.time.LocalDate

/**
 * @author RollW
 */
data class DailyChangeView(
    val date: LocalDate,
    val close: Double,
    val changePercent: Double,
    val currency: String,
) {
    companion object {

        @JvmStatic
        fun from(dailyChange: DailyChange): DailyChangeView = DailyChangeView(
            date = dailyChange.date,
            close = dailyChange.close.amount.toDouble(),
            changePercent = dailyChange.changePercent,
            currency = dailyChange.close.currency,
        )
    }
}
