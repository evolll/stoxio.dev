package com.lamprism.stoxio.market.fund.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object FundHoldingResourceKind : SystemResourceKind {
    override fun getName(): String = "FUND_HOLDING"
    override fun getAliases(): List<String> = listOf()
}
