package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.StreamingChatModel

/**
 * Adapter for deterministic, local model execution.
 *
 * @author RollW
 */
internal object MockAiModelAdapter : AiModelAdapter {

    override fun supports(connection: AiModelConnection): Boolean = connection is AiModelConnection.Mock

    override fun chatModel(configuration: AiModelRuntimeConfiguration): ChatModel {
        return MockChatModel(connection(configuration))
    }

    override fun streamingModel(configuration: AiModelRuntimeConfiguration): StreamingChatModel {
        return MockStreamingChatModel(connection(configuration))
    }

    private fun connection(configuration: AiModelRuntimeConfiguration): AiModelConnection.Mock {
        return configuration.connection as? AiModelConnection.Mock
            ?: error("Mock adapter requires a mock model connection.")
    }
}
