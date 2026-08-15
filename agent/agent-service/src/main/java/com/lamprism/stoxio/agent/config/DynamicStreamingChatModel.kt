package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelProvider
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler
import dev.langchain4j.model.openai.OpenAiStreamingChatModel
import java.time.Duration
import java.util.concurrent.locks.ReentrantLock

/**
 * A [StreamingChatModel] that resolves one profile from the model catalog. The delegate is cached
 * by its effective connection and execution settings and rebuilt when the profile changes, so admin
 * edits take effect on the next turn. Missing connection details are rejected
 * locally instead of sending placeholder credentials to the provider.
 *
 * Immutable: [modelResourceId] is baked at construction time. No ThreadLocal or mutable shared
 * profile selection is involved.
 *
 * @author RollW
 */
class DynamicStreamingChatModel(
    private val provider: AiModelProvider,
    private val modelResourceId: String,
) : StreamingChatModel {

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
    private var delegate: StreamingChatModel? = null

    override fun chat(request: ChatRequest, handler: StreamingChatResponseHandler) =
        resolve().chat(request, handler)

    private fun resolve(): StreamingChatModel {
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

    private fun build(key: ModelKey): StreamingChatModel {
        val builder = OpenAiStreamingChatModel.builder()
            .baseUrl(key.baseUrl)
            .apiKey(key.apiKey)
            .modelName(key.modelName)
            .maxTokens(key.maximumOutputTokens)
            .timeout(Duration.ofMinutes(3))
            .returnThinking(true)
            .sendThinking(true)
        if (key.reasoningEffort != null) {
            builder.reasoningEffort(key.reasoningEffort)
        }
        return builder.build()
    }
}
