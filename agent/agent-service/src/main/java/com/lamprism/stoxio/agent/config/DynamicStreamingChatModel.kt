package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.config.ConfigProvider
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.ChatResponse
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler
import dev.langchain4j.model.openai.OpenAiStreamingChatModel
import java.time.Duration

/**
 * Streaming variant of [DynamicChatModel]. Uses [OpenAiStreamingChatModel] which also speaks
 * the DeepSeek protocol.
 */
class DynamicStreamingChatModel(
    private val configProvider: ConfigProvider,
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
        if (current != null && key == cachedKey) return current
        return synchronized(lock) {
            if (delegate == null || key != cachedKey) {
                delegate = build(key)
                cachedKey = key
            }
            delegate!!
        }
    }

    private fun currentKey(): ModelKey = ModelKey(
        baseUrl = configProvider[AgentConfigKeys.BASE_URL, "https://api.openai.com/v1"],
        apiKey = configProvider[AgentConfigKeys.API_KEY, PLACEHOLDER_KEY],
        modelName = configProvider[AgentConfigKeys.MODEL_NAME, "gpt-4o-mini"],
    )

    private fun build(key: ModelKey): StreamingChatModel =
        OpenAiStreamingChatModel.builder()
            .baseUrl(key.baseUrl)
            .apiKey(key.apiKey)
            .modelName(key.modelName)
            .timeout(Duration.ofMinutes(3))
            .returnThinking(true)
            .sendThinking(true)
            .build()

    companion object {
        private const val PLACEHOLDER_KEY = "not-configured"
    }
}
