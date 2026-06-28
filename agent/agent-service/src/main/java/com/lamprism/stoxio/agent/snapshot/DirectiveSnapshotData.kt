package com.lamprism.stoxio.agent.snapshot

/**
 * JSON data and schema metadata produced by a directive snapshot fetcher.
 *
 * @author RollW
 */
data class DirectiveSnapshotData(
    val data: String,
    val schemaVersion: Int,
)
