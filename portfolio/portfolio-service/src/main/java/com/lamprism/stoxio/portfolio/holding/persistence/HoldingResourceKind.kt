package com.lamprism.stoxio.portfolio.holding.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object HoldingResourceKind : SystemResourceKind {
    override fun getName(): String = "HOLDING"
    override fun getAliases(): List<String> = listOf()
}
