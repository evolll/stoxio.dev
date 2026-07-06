package com.lamprism.stoxio.portfolio.holding.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object HoldingLotResourceKind : SystemResourceKind {
    override fun getName(): String = "HOLDING_LOT"
    override fun getAliases(): List<String> = listOf()
}
