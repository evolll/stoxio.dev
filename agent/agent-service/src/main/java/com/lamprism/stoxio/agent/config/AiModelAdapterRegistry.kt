package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.StreamingChatModel

/**
 * Resolves one model adapter for both regular and streaming execution.
 *
 * The OpenAI-compatible adapter handles the default connection subtype, while
 * the mock adapter handles the deterministic local connection subtype.
 *
 * @author RollW
 */
internal object AiModelAdapterRegistry {

    private val adapters: List<AiModelAdapter> = listOf(
        MockAiModelAdapter,
        OpenAiCompatibleAiModelAdapter,
    )

    fun chatModel(configuration: AiModelRuntimeConfiguration): ChatModel {
        return adapterFor(configuration).chatModel(configuration)
    }

    fun streamingModel(configuration: AiModelRuntimeConfiguration): StreamingChatModel {
        return adapterFor(configuration).streamingModel(configuration)
    }

    private fun adapterFor(configuration: AiModelRuntimeConfiguration): AiModelAdapter {
        return adapters.first { it.supports(configuration.connection) }
    }
}
