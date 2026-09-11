package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelConnection
import dev.langchain4j.model.chat.StreamingChatModel
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler

/**
 * Streaming adapter for the deterministic local mock provider.
 *
 * @author RollW
 */
internal class MockStreamingChatModel(
    private val connection: AiModelConnection.Mock,
) : StreamingChatModel {

    override fun doChat(chatRequest: ChatRequest, handler: StreamingChatResponseHandler) {
        MockModelResponse.waitForResponse(connection)
        val response = MockModelResponse.build(connection, chatRequest)
        val text = response.aiMessage().text()
        if (!text.isNullOrEmpty()) {
            handler.onPartialResponse(text)
        }
        handler.onCompleteResponse(response)
    }
}
