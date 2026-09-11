package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelConnection
import dev.langchain4j.model.chat.ChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.ChatResponse

/**
 * Non-streaming adapter for the deterministic local mock provider.
 *
 * @author RollW
 */
internal class MockChatModel(
    private val connection: AiModelConnection.Mock,
) : ChatModel {

    override fun doChat(chatRequest: ChatRequest): ChatResponse {
        MockModelResponse.waitForResponse(connection)
        return MockModelResponse.build(connection, chatRequest)
    }
}
