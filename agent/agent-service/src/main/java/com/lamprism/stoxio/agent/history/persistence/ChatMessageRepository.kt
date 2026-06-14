package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Stores chat messages. Uses a plain EntityManager (no Spring Data) to stay consistent with the
 * base repository pattern.
 *
 * @author RollW
 */
@Repository
class ChatMessageRepository(
    chatMessageDao: ChatMessageDao,
) : CommonRepository<ChatMessageEntity, String>(chatMessageDao) {

    fun findByConversation(conversationId: String): List<ChatMessageEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<String>(ChatMessageEntity_.CONVERSATION_ID), conversationId) },
            Sort.by(Sort.Direction.ASC, ChatMessageEntity_.CREATE_TIME_COLUMN),
        )

    /**
     * Returns the rows that still belong to the live window for [conversationId], oldest first. This
     * is the source the langchain4j chat memory window is rebuilt from.
     */
    fun findWindow(conversationId: String): List<ChatMessageEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<String>(ChatMessageEntity_.CONVERSATION_ID), conversationId),
                    cb.isTrue(root.get(ChatMessageEntity_.INCLUDED_IN_WINDOW)),
                )
            },
            Sort.by(Sort.Direction.ASC, ChatMessageEntity_.CREATE_TIME_COLUMN),
        )

    /**
     * Drops [conversationId] out of the live window by clearing the flag on its rows. The rows stay
     * in the table so the transcript is preserved.
     */
    @Transactional
    fun clearWindow(conversationId: String) {
        val window = findWindow(conversationId)
        if (window.isEmpty()) {
            return
        }
        window.forEach { it.includedInWindow = false }
        saveAll(window)
    }
}
