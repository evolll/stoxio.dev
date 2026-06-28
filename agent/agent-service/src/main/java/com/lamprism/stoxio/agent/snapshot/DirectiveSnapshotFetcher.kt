package com.lamprism.stoxio.agent.snapshot

/**
 * Produces stable by-value card data for one directive type.
 *
 * @author RollW
 */
interface DirectiveSnapshotFetcher {

    val cardType: String

    val schemaVersion: Int

    fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData?
}
