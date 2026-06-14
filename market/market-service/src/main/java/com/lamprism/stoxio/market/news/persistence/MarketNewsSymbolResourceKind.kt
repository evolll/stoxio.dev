package com.lamprism.stoxio.market.news.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object MarketNewsSymbolResourceKind : SystemResourceKind {
    override fun getName(): String = "MARKET_NEWS_SYMBOL"
    override fun getAliases(): List<String> = listOf()
}
