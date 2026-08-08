package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.BoardRankingItem
import com.lamprism.stoxio.market.board.BoardType
import java.time.LocalDate

/**
 * One board in a movers ranking: the self-owned id, type and name plus its latest stored close and
 * day change. Backs the board ranking section on the portfolio page.
 *
 * @author RollW
 */
data class BoardRankingView(
    val id: String,
    val type: BoardType,
    val name: String,
    val region: Region,
    val closeValue: Money,
    val changePercent: Double,
    val date: LocalDate,
    val quality: String,
    val coverage: Double?,
) {
    companion object {

        @JvmStatic
        fun from(item: BoardRankingItem): BoardRankingView = BoardRankingView(
            id = item.id,
            type = item.type,
            name = item.name,
            region = item.region,
            closeValue = item.closeValue,
            changePercent = item.changePercent,
            date = item.date,
            quality = item.quality,
            coverage = item.coverage,
        )
    }
}
