package com.lamprism.stoxio.agent.history.service

import com.lamprism.stoxio.agent.history.ConversationActivityStatsProvider
import com.lamprism.stoxio.agent.history.ConversationSummary
import com.lamprism.stoxio.agent.history.TokenUsageSummary
import com.lamprism.stoxio.agent.history.UserAgentStats
import com.lamprism.stoxio.agent.history.persistence.ChatMessageRepository
import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import org.springframework.stereotype.Service

/**
 * Default conversation activity statistics provider. Token usage is summed in this layer from each
 * message's metadata, so it needs no database JSON support and stays portable across databases.
 *
 * @author RollW
 */
@Service
class ConversationActivityStatsProviderImpl(
    private val conversationRepository: ConversationRepository,
    private val chatMessageRepository: ChatMessageRepository,
) : ConversationActivityStatsProvider {

    override fun listAllConversations(pageRequest: PageRequest): Page<ConversationSummary> {
        val page = conversationRepository.findAllPaged(pageRequest)
        return Page(
            content = page.content.map { it.toSummary() },
            page = page.page,
            size = page.size,
            total = page.total,
        )
    }

    override fun conversationCount(): Long {
        return conversationRepository.countAll()
    }

    override fun aggregateTokenUsage(userId: Long): TokenUsageSummary {
        return userAgentStats(userId).tokenUsage
    }

    override fun userAgentStats(userId: Long): UserAgentStats {
        val conversations = conversationRepository.findByUser(userId)
        if (conversations.isEmpty()) {
            return UserAgentStats(0, 0, TokenUsageSummary.EMPTY)
        }
        val conversationIds = conversations.map { it.resourceId }
        val messages = chatMessageRepository.findByConversationIds(conversationIds)
        var input = 0L
        var output = 0L
        var total = 0L
        var measured = 0L
        for (message in messages) {
            val usage = message.metadata ?: continue
            if (usage.inputTokens == null && usage.outputTokens == null && usage.totalTokens == null) {
                continue
            }
            input += (usage.inputTokens ?: 0).toLong()
            output += (usage.outputTokens ?: 0).toLong()
            total += (usage.totalTokens ?: 0).toLong()
            measured++
        }
        return UserAgentStats(
            conversationCount = conversations.size.toLong(),
            messageCount = messages.size.toLong(),
            tokenUsage = TokenUsageSummary(input, output, total, measured),
        )
    }
}
