package com.lamprism.stoxio.portfolio.analysis.pnl.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object DailyPnlResourceKind : SystemResourceKind {
    override fun getName(): String = "PORTFOLIO_DAILY_PNL"
    override fun getAliases(): List<String> = listOf()
}
