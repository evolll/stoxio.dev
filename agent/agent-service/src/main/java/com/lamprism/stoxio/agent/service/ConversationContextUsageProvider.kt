package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.config.SystemPromptProvider
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.runtime.AdvisorToolRegistry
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
class ConversationContextUsageProvider(
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val systemPromptProvider: SystemPromptProvider,
    private val toolRegistry: AdvisorToolRegistry,
    private val aiModelProvider: AiModelProvider,
) {

    private val estimators = ConcurrentHashMap<String, OpenAiTokenCountEstimator>()
    private val toolSpecificationText = toolRegistry.specifications().joinToString("\n") { it.toString() }

    fun estimate(conversationId: String, tier: AiModelTier): Int? {
        val memoryMessages = chatMemoryStore.getProjectedMessages(conversationId)
        if (memoryMessages.isEmpty()) {
            return null
        }
        val messages = listOf(SystemMessage.from(systemPromptProvider.apply(conversationId))) + memoryMessages
        val modelName = aiModelProvider.resolve(tier)?.modelName ?: DEFAULT_ESTIMATOR_MODEL
        return estimate(modelName, messages)
    }

    private fun estimate(modelName: String, messages: List<ChatMessage>): Int {
        val estimator = estimator(modelName) ?: estimator(DEFAULT_ESTIMATOR_MODEL)
        if (estimator == null) {
            return roughEstimate(messages) + roughEstimate(toolSpecificationText)
        }
        val messageTokens = runCatching { estimator.estimateTokenCountInMessages(messages) }
            .getOrNull()
        if (messageTokens == null) {
            return roughEstimate(messages) + roughEstimate(toolSpecificationText)
        }
        return messageTokens + estimateToolSpecificationTokens(estimator)
    }

    private fun estimateToolSpecificationTokens(estimator: OpenAiTokenCountEstimator): Int {
        if (toolSpecificationText.isBlank()) {
            return 0
        }
        return runCatching { estimator.estimateTokenCountInText(toolSpecificationText) }
            .getOrDefault(roughEstimate(toolSpecificationText))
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
    }
}
