package com.lamprism.stoxio.market.board.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object BoardDailyResourceKind : SystemResourceKind {
    override fun getName(): String = "BOARD_DAILY"
    override fun getAliases(): List<String> = listOf()
}
