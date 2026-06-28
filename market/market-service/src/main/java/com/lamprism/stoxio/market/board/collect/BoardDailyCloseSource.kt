package com.lamprism.stoxio.market.board.collect

import com.lamprism.stoxio.market.persistence.BoardEntity
import java.time.LocalDate

/**
 * Source of one board's end-of-day close.
 *
 * @author RollW
 */
interface BoardDailyCloseSource {

    val sourceName: String

    fun fetch(board: BoardEntity, date: LocalDate): BoardDailyClose?
}
