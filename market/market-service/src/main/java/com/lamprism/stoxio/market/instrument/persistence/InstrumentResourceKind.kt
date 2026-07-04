package com.lamprism.stoxio.market.instrument.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object InstrumentResourceKind : SystemResourceKind {
    override fun getName(): String = "INSTRUMENT"
    override fun getAliases(): List<String> = listOf()
}
