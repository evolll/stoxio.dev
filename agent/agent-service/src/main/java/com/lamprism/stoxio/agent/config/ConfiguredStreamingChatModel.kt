package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler

/**
 * Immutable streaming model built from one catalog snapshot.
 *
 * @author RollW
 */
class ConfiguredStreamingChatModel(
    configuration: AiModelRuntimeConfiguration,
) : StreamingChatModel {

    private val delegate = AiModelAdapterRegistry.streamingModel(configuration)

    override fun chat(request: ChatRequest, handler: StreamingChatResponseHandler) =
        delegate.chat(request, handler)
}
