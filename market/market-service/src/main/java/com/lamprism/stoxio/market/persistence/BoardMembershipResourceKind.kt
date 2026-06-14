package com.lamprism.stoxio.market.persistence

import tech.rollw.common.web.system.SystemResourceKind

object BoardMembershipResourceKind : SystemResourceKind {
    override fun getName(): String = "BOARD_MEMBERSHIP"
    override fun getAliases(): List<String> = listOf()
}
