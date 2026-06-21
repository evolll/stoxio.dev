package com.lamprism.stoxio.agent.history.service

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class ConversationUserResolverImpl(
    private val conversationRepository: ConversationRepository,
) : ConversationUserResolver {

    override fun resolveUserId(conversationId: String): Long? {
        val normalized = conversationId.trim()
        if (normalized.isEmpty()) {
            return null
        }
        return runCatching {
            conversationRepository.findById(normalized)
                .orElse(null)
                ?.takeUnless { it.deleted }
                ?.userId
        }.getOrNull()
    }
}
