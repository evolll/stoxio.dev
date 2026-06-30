package com.lamprism.stoxio.market.profile.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object InstrumentProfileResourceKind : SystemResourceKind {
    override fun getName(): String = "INSTRUMENT_PROFILE"
    override fun getAliases(): List<String> = listOf()
}
