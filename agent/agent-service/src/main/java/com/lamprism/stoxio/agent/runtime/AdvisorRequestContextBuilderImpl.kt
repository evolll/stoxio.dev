package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.config.SystemPromptProvider
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import dev.langchain4j.data.message.ChatMessage
import dev.langchain4j.data.message.SystemMessage
import dev.langchain4j.data.message.UserMessage
import org.springframework.stereotype.Component

/**
 * Builds request context from persisted memory, the system prompt, and the current tool projection.
 *
 * @author RollW
 */
@Component
internal class AdvisorRequestContextBuilderImpl(
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val systemPromptProvider: SystemPromptProvider,
    private val toolRegistry: AdvisorToolRegistry,
) : AdvisorRequestContextBuilder {

    override fun build(
        conversationId: String,
        userMessageOverride: String?,
    ): AdvisorRequestContext = build(
        conversationId = conversationId,
        history = chatMemoryStore.getMessages(conversationId),
        userMessageOverride = userMessageOverride,
        headless = false,
    )

    override fun buildHeadless(
        conversationId: String,
        userMessageOverride: String?,
    ): AdvisorRequestContext = build(
        conversationId = conversationId,
        history = chatMemoryStore.getMessages(conversationId),
        userMessageOverride = userMessageOverride,
        headless = true,
    )

    override fun buildProjected(conversationId: String): AdvisorRequestContext = build(
        conversationId = conversationId,
        history = chatMemoryStore.getProjectedMessages(conversationId),
        userMessageOverride = null,
        headless = false,
    )

    private fun build(
        conversationId: String,
        history: List<ChatMessage>,
        userMessageOverride: String?,
        headless: Boolean,
    ): AdvisorRequestContext {
        val messages = if (userMessageOverride.isNullOrBlank()) {
            history
        } else {
            UserMessage.replaceLast(history, UserMessage.from(userMessageOverride))
        }
        val fullMessages = listOf(SystemMessage.from(systemPromptProvider.apply(conversationId))) + messages
        return AdvisorRequestContext(
            messages = fullMessages,
            tools = toolRegistry.snapshot(conversationId, fullMessages, headless),
        )
    }
}
