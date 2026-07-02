package com.lamprism.stoxio.agent.snapshot

import java.time.Instant

/**
 * Historical data captured for one rendered directive occurrence in an assistant message.
 *
 * @author RollW
 */
data class DirectiveSnapshot(
    val messageId: String,
    val directiveIndex: Int,
    val cardType: String,
    val schemaVersion: Int,
    val payload: DirectiveSnapshotPayload,
    val createdAt: Instant,
)
