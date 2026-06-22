package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import dev.langchain4j.model.ModelProvider
import dev.langchain4j.model.chat.Capability
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.request.ChatRequestParameters
import dev.langchain4j.model.chat.response.ChatResponse
import dev.langchain4j.model.openai.OpenAiChatModel

/**
 * A [ChatModel] whose provider, endpoint, key and model name are resolved from the model catalog on
 * each call. Reads the first enabled entry (lowest tier) and caches the delegate until the entry
 * changes, so admin edits take effect on the next turn without a restart. Missing connection details
 * are rejected locally instead of sending placeholder credentials to the provider.
 *
 * @author RollW
 */
class DynamicChatModel(
    private val provider: AiModelProvider,
    private val tier: AiModelTier,
) : ChatModel {

    private data class ModelKey(
        val baseUrl: String,
        val apiKey: String,
        val modelName: String,
    )

    private val lock = Any()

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
        return synchronized(lock) {
            if (delegate == null || key != cachedKey) {
                delegate = build(key)
                cachedKey = key
            }
            delegate!!
        }
    }

    private fun currentKey(): ModelKey {
        val conn = provider.resolve(tier)
            ?: throw IllegalStateException("No enabled AI model configured for tier $tier.")
        if (conn.baseUrl.isBlank()) {
            throw IllegalStateException("AI model for tier $tier has no base URL configured.")
        }
        if (conn.apiKey.isBlank()) {
            throw IllegalStateException("AI model '${conn.modelName}' for tier $tier has no API key configured.")
        }
        return ModelKey(
            baseUrl = conn.baseUrl.trim(),
            apiKey = conn.apiKey.trim(),
            modelName = conn.modelName.trim(),
        )
    }

    private fun build(key: ModelKey): ChatModel =
        OpenAiChatModel.builder()
            .baseUrl(key.baseUrl)
            .apiKey(key.apiKey)
            .modelName(key.modelName)
            .returnThinking(true)
            .sendThinking(true)
            .build()
}
