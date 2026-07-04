package com.lamprism.stoxio.market.candle.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object CandleResourceKind : SystemResourceKind {
    override fun getName(): String = "CANDLE"
    override fun getAliases(): List<String> = listOf()
}
