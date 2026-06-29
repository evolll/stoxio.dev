package com.lamprism.stoxio.portfolio.event.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object PortfolioEventResourceKind : SystemResourceKind {
    override fun getName(): String = "portfolio_event"

    override fun getAliases(): List<String> = emptyList()
}
