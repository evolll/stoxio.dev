package com.lamprism.stoxio.portfolio.event.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object InstrumentEventResourceKind : SystemResourceKind {
    override fun getName(): String = "instrument_event"

    override fun getAliases(): List<String> = emptyList()
}
