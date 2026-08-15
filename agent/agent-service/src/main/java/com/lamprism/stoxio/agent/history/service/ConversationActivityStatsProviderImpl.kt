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

    override fun listAllConversations(keyword: String?, pageRequest: PageRequest): Page<ConversationSummary> {
        val page = conversationRepository.findAllPaged(keyword, pageRequest)
        return Page(
            content = page.content.map { it.toSummary() },
            page = page.page,
            size = page.size,
            total = page.total,
        )
    }

    override fun listConversationsForUser(
        userId: Long,
        keyword: String?,
        pageRequest: PageRequest,
    ): Page<ConversationSummary> {
        val page = conversationRepository.findByUser(userId, keyword, pageRequest)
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
        var conversationPageNumber = 0
        var conversationCount = 0L
        var messageCount = 0L
        var input = 0L
        var output = 0L
        var total = 0L
        var measured = 0L
        while (true) {
            val conversationPage = conversationRepository.findByUser(
                userId,
                pageRequest = PageRequest(conversationPageNumber, CONVERSATION_BATCH_SIZE),
            )
            if (conversationPageNumber == 0) {
                conversationCount = conversationPage.total
            }
            if (conversationPage.content.isEmpty()) {
                break
            }
            var messagePageNumber = 0
            while (true) {
                val messagePage = chatMessageRepository.findByConversationIds(
                    conversationPage.content.map { it.resourceId },
                    PageRequest(messagePageNumber, MESSAGE_BATCH_SIZE),
                )
                for (message in messagePage.content) {
                    messageCount++
                    val usage = message.metadata ?: continue
                    if (usage.inputTokens == null && usage.outputTokens == null && usage.totalTokens == null) {
                        continue
                    }
                    input += (usage.inputTokens ?: 0).toLong()
                    output += (usage.outputTokens ?: 0).toLong()
                    total += (usage.totalTokens ?: 0).toLong()
                    measured++
                }
                if (messagePage.content.size < MESSAGE_BATCH_SIZE) {
                    break
                }
                messagePageNumber++
            }
            if (conversationPage.content.size < CONVERSATION_BATCH_SIZE) {
                break
            }
            conversationPageNumber++
        }
        return UserAgentStats(
            conversationCount = conversationCount,
            messageCount = messageCount,
            tokenUsage = TokenUsageSummary(input, output, total, measured),
        )
    }

    companion object {
        private const val CONVERSATION_BATCH_SIZE = 100
        private const val MESSAGE_BATCH_SIZE = 500
    }
}
