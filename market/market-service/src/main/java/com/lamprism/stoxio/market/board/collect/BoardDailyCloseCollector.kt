package com.lamprism.stoxio.market.board.collect

import com.lamprism.stoxio.market.board.persistence.BoardEntity
import java.time.LocalDate

/**
 * Collects one board's end-of-day close.
 *
 * @author RollW
 */
interface BoardDailyCloseCollector {

    val sourceName: String

    fun fetch(board: BoardEntity, date: LocalDate): BoardDailyClose?
}
