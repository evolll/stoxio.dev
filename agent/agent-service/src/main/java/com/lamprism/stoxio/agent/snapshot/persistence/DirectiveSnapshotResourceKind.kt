package com.lamprism.stoxio.agent.snapshot.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * Resource kind for internal directive snapshot rows.
 *
 * @author RollW
 */
object DirectiveSnapshotResourceKind : SystemResourceKind {

    override fun getName(): String = "directive_snapshot"

    override fun getAliases(): List<String> = emptyList()
}
