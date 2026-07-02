package com.lamprism.stoxio.agent.snapshot

/**
 * Produces stable snapshot data for one or more directive types.
 *
 * @author RollW
 */
interface DirectiveSnapshotFetcher {

    val cardTypes: Set<String>

    val schemaVersion: Int

    fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData?
}
