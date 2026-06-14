package com.lamprism.stoxio.market.persistence

import tech.rollw.common.web.system.SystemResourceKind

object InstrumentResourceKind : SystemResourceKind {
    override fun getName(): String = "INSTRUMENT"
    override fun getAliases(): List<String> = listOf()
}
