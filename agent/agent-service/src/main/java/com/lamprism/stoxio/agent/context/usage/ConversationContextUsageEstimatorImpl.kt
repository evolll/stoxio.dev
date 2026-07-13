package com.lamprism.stoxio.agent.context.usage

import com.lamprism.stoxio.agent.config.SystemPromptProvider
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelProvider
import dev.langchain4j.data.message.ChatMessage
import dev.langchain4j.data.message.SystemMessage
import dev.langchain4j.model.openai.OpenAiTokenCountEstimator
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Estimates the current model context size from the projected conversation window. The projection is
 * the same summary-plus-tail view that the next advisor request will read from memory.
 *
 * @author RollW
 */
@Component
class ConversationContextUsageEstimatorImpl(
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val systemPromptProvider: SystemPromptProvider,
    private val aiModelProvider: AiModelProvider,
) : ConversationContextUsageEstimator {

    private val estimators = ConcurrentHashMap<String, OpenAiTokenCountEstimator>()

    override fun estimate(conversationId: String, modelResourceId: String): Int? {
        val memoryMessages = chatMemoryStore.getProjectedMessages(conversationId)
        if (memoryMessages.isEmpty()) {
            return null
        }
        val messages = listOf(SystemMessage.from(systemPromptProvider.apply(conversationId))) + memoryMessages
        val modelName = aiModelProvider.resolve(modelResourceId)?.connection?.modelName ?: DEFAULT_ESTIMATOR_MODEL
        return estimate(modelName, messages) + TOOL_SPECIFICATION_TOKEN_BUFFER
    }

    private fun estimate(modelName: String, messages: List<ChatMessage>): Int {
        val estimator = estimator(modelName) ?: estimator(DEFAULT_ESTIMATOR_MODEL)
        if (estimator == null) {
            return roughEstimate(messages)
        }
        val messageTokens = runCatching { estimator.estimateTokenCountInMessages(messages) }
            .getOrNull()
        if (messageTokens == null) {
            return roughEstimate(messages)
        }
        return messageTokens
    }

    private fun estimator(modelName: String): OpenAiTokenCountEstimator? =
        runCatching { estimators.computeIfAbsent(modelName) { OpenAiTokenCountEstimator(it) } }
            .getOrNull()

    private fun roughEstimate(messages: List<ChatMessage>): Int =
        messages.sumOf { roughEstimate(it.toString()) }

    private fun roughEstimate(text: String): Int {
        if (text.isBlank()) {
            return 0
        }
        return (text.length + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN
    }

    companion object {
        private const val DEFAULT_ESTIMATOR_MODEL = "gpt-4o-mini"
        private const val CHARS_PER_TOKEN = 4
        private const val TOOL_SPECIFICATION_TOKEN_BUFFER = 2_048
    }
}
