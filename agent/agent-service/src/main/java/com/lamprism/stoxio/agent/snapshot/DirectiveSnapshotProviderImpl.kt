package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.agent.snapshot.persistence.DirectiveSnapshotRepository
import org.springframework.stereotype.Component

/**
 * Provides captured directive snapshots for all active messages in a conversation.
 *
 * @author RollW
 */
@Component
class DirectiveSnapshotProviderImpl(
    private val conversationHistory: ConversationHistory,
    private val repository: DirectiveSnapshotRepository,
) : DirectiveSnapshotProvider {

    override fun snapshots(conversationId: String): List<DirectiveSnapshot> {
        val messageIds = conversationHistory.listMessages(conversationId).map { it.id }
        return repository.findByMessageIds(messageIds).map { it.toSnapshot() }
    }
}
