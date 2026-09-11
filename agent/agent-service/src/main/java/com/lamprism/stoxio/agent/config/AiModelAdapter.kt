package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.StreamingChatModel

/**
 * Creates the chat model implementations supported by the agent service.
 *
 * @author RollW
 */
internal interface AiModelAdapter {

    fun supports(connection: AiModelConnection): Boolean

    fun chatModel(configuration: AiModelRuntimeConfiguration): ChatModel

    fun streamingModel(configuration: AiModelRuntimeConfiguration): StreamingChatModel
}
