package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler
import dev.langchain4j.model.openai.OpenAiStreamingChatModel
import java.time.Duration

/**
 * Immutable streaming model built from one catalog snapshot.
 *
 * @author RollW
 */
class ConfiguredStreamingChatModel(
    configuration: AiModelRuntimeConfiguration,
) : StreamingChatModel {

    private val delegate = build(configuration)

    override fun chat(request: ChatRequest, handler: StreamingChatResponseHandler) =
        delegate.chat(request, handler)

    private fun build(configuration: AiModelRuntimeConfiguration): StreamingChatModel {
        val connection = configuration.connection
        val baseUrl = connection.baseUrl.trim()
        require(baseUrl.isNotBlank()) { "AI model base URL must not be blank." }
        val apiKey = connection.apiKey?.trim()?.ifEmpty { null }
            ?: throw IllegalStateException("AI model '${connection.modelName}' has no API key configured.")
        val builder = OpenAiStreamingChatModel.builder()
            .baseUrl(baseUrl)
            .apiKey(apiKey)
            .modelName(connection.modelName.trim())
            .maxTokens(configuration.execution.maximumOutputTokens)
            .timeout(Duration.ofMinutes(3))
            .returnThinking(true)
            .sendThinking(true)
        configuration.execution.reasoningEffort?.trim()?.ifEmpty { null }?.let(builder::reasoningEffort)
        return builder.build()
    }
}
