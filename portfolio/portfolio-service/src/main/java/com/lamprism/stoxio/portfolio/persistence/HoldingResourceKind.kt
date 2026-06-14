package com.lamprism.stoxio.portfolio.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object HoldingResourceKind : SystemResourceKind {
    override fun getName(): String = "HOLDING"
    override fun getAliases(): List<String> = listOf()
}
