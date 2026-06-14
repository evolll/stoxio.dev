package com.lamprism.stoxio.market.persistence

import tech.rollw.common.web.system.SystemResourceKind

object CandleResourceKind : SystemResourceKind {
    override fun getName(): String = "CANDLE"
    override fun getAliases(): List<String> = listOf()
}
