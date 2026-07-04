package com.lamprism.stoxio.market.board.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object BoardMembershipResourceKind : SystemResourceKind {
    override fun getName(): String = "BOARD_MEMBERSHIP"
    override fun getAliases(): List<String> = listOf()
}
