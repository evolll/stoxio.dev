package com.lamprism.stoxio.market.composition.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * Resource kind for composition snapshots.
 *
 * @author RollW
 */
object CompositionSnapshotResourceKind : SystemResourceKind {
    override fun getName(): String = "COMPOSITION_SNAPSHOT"
    override fun getAliases(): List<String> = listOf()
}
