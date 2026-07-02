package com.lamprism.stoxio.agent.snapshot

/**
 * Payload and schema metadata produced by a directive snapshot fetcher.
 *
 * @author RollW
 */
data class DirectiveSnapshotData(
    val payload: DirectiveSnapshotPayload,
    val schemaVersion: Int,
)
