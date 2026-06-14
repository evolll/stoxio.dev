package com.lamprism.stoxio.market.news.persistence

import tech.rollw.common.web.system.SystemResourceKind

object MarketNewsResourceKind : SystemResourceKind {
    override fun getName(): String = "MARKET_NEWS"
    override fun getAliases(): List<String> = listOf()
}
