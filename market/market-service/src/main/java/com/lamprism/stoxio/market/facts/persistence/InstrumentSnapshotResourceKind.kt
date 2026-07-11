package com.lamprism.stoxio.market.facts.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object InstrumentSnapshotResourceKind : SystemResourceKind {
    override fun getName(): String = "INSTRUMENT_SNAPSHOT"
    override fun getAliases(): List<String> = listOf()
}
