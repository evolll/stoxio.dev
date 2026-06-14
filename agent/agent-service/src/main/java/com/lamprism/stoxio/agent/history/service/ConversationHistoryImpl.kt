package com.lamprism.stoxio.agent.history.service

import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.agent.history.ConversationSummary
import com.lamprism.stoxio.agent.history.persistence.ChatMessageEntity
import com.lamprism.stoxio.agent.history.persistence.ChatMessageRepository
import com.lamprism.stoxio.agent.history.persistence.ConversationEntity
import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.id.IdentifierGenerator
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * @author RollW
 */
@Service
open class ConversationHistoryImpl(
    private val conversationRepository: ConversationRepository,
    private val chatMessageRepository: ChatMessageRepository,
    private val identifierGenerator: IdentifierGenerator,
) : ConversationHistory {

    @Transactional
    override fun startConversation(userId: Long, title: String): ConversationSummary {
        val entity = ConversationEntity().apply {
            this.id = identifierGenerator.nextId()
            this.userId = userId
            this.title = title
        }
        return conversationRepository.save(entity).toSummary()
    }

    @Transactional
    override fun appendUser(conversationId: String, text: String): ChatMessage {
        val entity = ChatMessageEntity.create(
            id = identifierGenerator.nextId(),
            conversationId = conversationId,
            role = ChatMessageEntity.ROLE_USER,
            content = ChatMessageContent.userText(text),
        )
        return chatMessageRepository.save(entity).toMessage()
    }

    @Transactional
    override fun appendAssistant(
        conversationId: String,
        content: ChatMessageContent,
        metadata: ChatMessageMetadata?,
    ): ChatMessage {
        val entity = ChatMessageEntity.create(
            id = identifierGenerator.nextId(),
            conversationId = conversationId,
            role = ChatMessageEntity.ROLE_ASSISTANT,
            content = content,
            metadata = metadata,
        )
        return chatMessageRepository.save(entity).toMessage()
    }

    override fun listConversations(userId: Long): List<ConversationSummary> =
        conversationRepository.findByUser(userId).map { it.toSummary() }

    override fun listConversations(userId: Long, pageRequest: PageRequest): Page<ConversationSummary> {
        val page = conversationRepository.findByUser(userId, pageRequest)
        return Page(page.content.map { it.toSummary() }, page.page, page.size, page.total)
    }

    override fun listMessages(conversationId: String): List<ChatMessage> =
        chatMessageRepository.findByConversation(conversationId).map { it.toMessage() }

    override fun isOwner(conversationId: String, userId: Long): Boolean =
        conversationRepository.findById(conversationId).orElse(null)?.userId == userId
}
