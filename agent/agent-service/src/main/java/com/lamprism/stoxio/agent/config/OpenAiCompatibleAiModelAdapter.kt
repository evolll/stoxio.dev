package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.openai.OpenAiChatModel
import dev.langchain4j.model.openai.OpenAiStreamingChatModel
import java.time.Duration

/**
 * Adapter for the existing OpenAI-compatible model configuration.
 *
 * @author RollW
 */
internal object OpenAiCompatibleAiModelAdapter : AiModelAdapter {

    override fun supports(connection: AiModelConnection): Boolean =
        connection is AiModelConnection.OpenAiCompatible

    override fun chatModel(configuration: AiModelRuntimeConfiguration): ChatModel {
        val settings = settings(configuration)
        val builder = OpenAiChatModel.builder()
            .baseUrl(settings.baseUrl)
            .apiKey(settings.apiKey)
            .modelName(settings.modelName)
            .maxTokens(settings.maximumOutputTokens)

        settings.reasoningEffort?.let(builder::reasoningEffort)
        return builder.build()
    }

    override fun streamingModel(configuration: AiModelRuntimeConfiguration): StreamingChatModel {
        val settings = settings(configuration)
        val builder = OpenAiStreamingChatModel.builder()
            .baseUrl(settings.baseUrl)
            .apiKey(settings.apiKey)
            .modelName(settings.modelName)
            .maxTokens(settings.maximumOutputTokens)
            .timeout(Duration.ofMinutes(3))
            .returnThinking(true)
            .sendThinking(true)

        settings.reasoningEffort?.let(builder::reasoningEffort)
        return builder.build()
    }

    private fun settings(configuration: AiModelRuntimeConfiguration): Settings {
        val connection = connection(configuration)
        val baseUrl = connection.baseUrl.trim()
        require(baseUrl.isNotEmpty()) { "AI model base URL must not be blank." }

        val apiKey = connection.apiKey?.trim().orEmpty()
        require(apiKey.isNotEmpty()) { "AI model '${connection.modelName}' has no API key configured." }

        val modelName = connection.modelName.trim()
        require(modelName.isNotEmpty()) { "AI model name must not be blank." }

        return Settings(
            baseUrl = baseUrl,
            apiKey = apiKey,
            modelName = modelName,
            maximumOutputTokens = configuration.execution.maximumOutputTokens,
            reasoningEffort = configuration.execution.reasoningEffort?.trim()?.takeIf(String::isNotEmpty),
        )
    }

    private fun connection(configuration: AiModelRuntimeConfiguration): AiModelConnection.OpenAiCompatible {
        return configuration.connection as? AiModelConnection.OpenAiCompatible
            ?: error("OpenAI-compatible adapter requires an OpenAI-compatible model connection.")
    }

    private data class Settings(
        val baseUrl: String,
        val apiKey: String,
        val modelName: String,
        val maximumOutputTokens: Int,
        val reasoningEffort: String?,
    )
}
