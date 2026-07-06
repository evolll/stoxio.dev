package com.lamprism.stoxio.market.board.collector

import java.time.LocalDate

/**
 * Collects one board's end-of-day close.
 *
 * @author RollW
 */
interface BoardDailyCloseCollector {

    val provider: String

    fun fetch(board: BoardDailyCloseTarget, date: LocalDate): BoardDailyClose?
}
