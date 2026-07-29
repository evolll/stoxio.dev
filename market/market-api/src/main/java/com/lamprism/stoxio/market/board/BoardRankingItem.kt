package com.lamprism.stoxio.market.board

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Region
import java.time.LocalDate

/**
 * One entry in a board movers ranking: a board with its most recent stored close and day change.
 *
 * The ranking is built from the stored end-of-day series, so [date] is the latest day a close was
 * stored for the board, not necessarily today. [changePercent] is what the ranking is ordered by.
 *
 * @param id the self-owned canonical board id ("BOARD_TYPE.slug")
 * @param type the board kind
 * @param name the display name
 * @param closeValue the board's stored close on [date]
 * @param changePercent the board's day change percent on [date]
 * @param date the date of the latest stored close
 *
 * @author RollW
 */
data class BoardRankingItem(
    val id: String,
    val type: BoardType,
    val name: String,
    val region: Region,
    val closeValue: Money,
    val changePercent: Double,
    val date: LocalDate,
    val quality: String,
    val coverage: Double?,
)
