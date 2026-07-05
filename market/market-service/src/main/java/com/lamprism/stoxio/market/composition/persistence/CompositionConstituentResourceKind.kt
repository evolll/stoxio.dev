package com.lamprism.stoxio.market.composition.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * Resource kind for composition constituents.
 *
 * @author RollW
 */
object CompositionConstituentResourceKind : SystemResourceKind {
    override fun getName(): String = "COMPOSITION_CONSTITUENT"
    override fun getAliases(): List<String> = listOf()
}
