package com.lamprism.stoxio.portfolio.trade.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object TradeResourceKind : SystemResourceKind {
    override fun getName(): String = "TRADE"

    override fun getAliases(): List<String> = listOf()
}
