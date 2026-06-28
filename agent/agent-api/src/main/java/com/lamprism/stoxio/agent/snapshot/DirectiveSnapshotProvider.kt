package com.lamprism.stoxio.agent.snapshot

/**
 * Reads captured directive snapshots for a conversation.
 *
 * @author RollW
 */
interface DirectiveSnapshotProvider {

    fun snapshots(conversationId: String): List<DirectiveSnapshot>
}
