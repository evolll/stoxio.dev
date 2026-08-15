package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import dev.langchain4j.model.ModelProvider
import dev.langchain4j.model.chat.Capability
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.request.ChatRequestParameters
import dev.langchain4j.model.chat.response.ChatResponse
import dev.langchain4j.model.openai.OpenAiChatModel
import java.util.concurrent.locks.ReentrantLock

/**
 * A [ChatModel] whose provider, endpoint, key and model name are resolved from the model catalog on
 * each call. It caches the delegate until the profile configuration changes, so admin edits take
 * effect on the next turn without a restart. Missing connection details
 * are rejected locally instead of sending placeholder credentials to the provider.
 *
 * @author RollW
 */
class DynamicChatModel(
    private val provider: AiModelProvider,
    private val modelResourceId: String,
) : ChatModel {

    private data class ModelKey(
        val baseUrl: String,
        val apiKey: String,
        val modelName: String,
        val maximumOutputTokens: Int,
        val reasoningEffort: String?,
    )

    private val lock = ReentrantLock()

    @Volatile
    private var cachedKey: ModelKey? = null

    @Volatile
    private var delegate: ChatModel? = null

    override fun chat(request: ChatRequest): ChatResponse = resolve().chat(request)

    override fun defaultRequestParameters(): ChatRequestParameters = resolve().defaultRequestParameters()

    override fun provider(): ModelProvider = resolve().provider()

    override fun supportedCapabilities(): Set<Capability> = resolve().supportedCapabilities()

    private fun resolve(): ChatModel {
        val key = currentKey()
        val current = delegate
        if (current != null && key == cachedKey) {
            return current
        }
        lock.lock()
        return try {
            if (delegate == null || key != cachedKey) {
                delegate = build(key)
                cachedKey = key
            }
            delegate!!
        } finally {
            lock.unlock()
        }
    }

    private fun currentKey(): ModelKey {
        val configuration = provider.resolve(modelResourceId)
            ?: throw IllegalStateException("No enabled AI model configured for resource ID $modelResourceId.")
        val conn = configuration.connection
        if (conn.baseUrl.isBlank()) {
            throw IllegalStateException("AI model '$modelResourceId' has no base URL configured.")
        }
        val apiKey = conn.apiKey?.trim()?.ifEmpty { null }
            ?: throw IllegalStateException("AI model '${conn.modelName}' has no API key configured.")
        return ModelKey(
            baseUrl = conn.baseUrl.trim(),
            apiKey = apiKey,
            modelName = conn.modelName.trim(),
            maximumOutputTokens = configuration.execution.maximumOutputTokens,
            reasoningEffort = configuration.execution.reasoningEffort?.trim()?.ifEmpty { null },
        )
    }

    private fun build(key: ModelKey): ChatModel {
        val builder = OpenAiChatModel.builder()
            .baseUrl(key.baseUrl)
            .apiKey(key.apiKey)
            .modelName(key.modelName)
            .maxTokens(key.maximumOutputTokens)
            .returnThinking(true)
            .sendThinking(true)
        if (key.reasoningEffort != null) {
            builder.reasoningEffort(key.reasoningEffort)
        }
        return builder.build()
    }
}
