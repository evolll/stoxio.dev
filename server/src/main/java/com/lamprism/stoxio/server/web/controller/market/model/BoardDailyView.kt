package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.board.BoardDailyPoint
import java.time.LocalDate

/**
 * One board's end-of-day value, backing a board trend view.
 *
 * @author RollW
 */
data class BoardDailyView(
    val date: LocalDate,
    val closeValue: Money,
    val changePercent: Double,
    val quality: String,
    val coverage: Double?,
) {
    companion object {

        @JvmStatic
        fun from(point: BoardDailyPoint): BoardDailyView = BoardDailyView(
            date = point.date,
            closeValue = point.closeValue,
            changePercent = point.changePercent,
            quality = point.quality,
            coverage = point.coverage,
        )
    }
}
