package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.model.AiModelTier
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler
import dev.langchain4j.model.openai.OpenAiStreamingChatModel
import java.time.Duration

/**
 * A [StreamingChatModel] that resolves from the model catalog, pinned to one [tier]. The delegate
 * is cached keyed by (baseUrl, apiKey, modelName) and rebuilt only when the catalog row for this
 * tier changes, so admin edits take effect on the next turn. Missing connection details are rejected
 * locally instead of sending placeholder credentials to the provider.
 *
 * Immutable: [tier] is baked at construction time. No ThreadLocal, no mutable shared state — the
 * caller (the advisor factory) creates one per request.
 *
 * @author RollW
 */
class DynamicStreamingChatModel(
    private val provider: AiModelProvider,
    private val tier: AiModelTier,
) : StreamingChatModel {

    private data class ModelKey(
        val baseUrl: String,
        val apiKey: String,
        val modelName: String,
    )

    private val lock = Any()

    @Volatile
    private var cachedKey: ModelKey? = null

    @Volatile
    private var delegate: StreamingChatModel? = null

    override fun chat(request: ChatRequest, handler: StreamingChatResponseHandler) =
        resolve().chat(request, handler)

    private fun resolve(): StreamingChatModel {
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

    private fun build(key: ModelKey): StreamingChatModel =
        OpenAiStreamingChatModel.builder()
            .baseUrl(key.baseUrl)
            .apiKey(key.apiKey)
            .modelName(key.modelName)
            .timeout(Duration.ofMinutes(3))
            .returnThinking(true)
            .sendThinking(true)
            .build()
}
