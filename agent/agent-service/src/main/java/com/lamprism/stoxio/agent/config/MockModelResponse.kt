package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelConnection
import dev.langchain4j.data.message.AiMessage
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.ChatResponse
import dev.langchain4j.model.output.TokenUsage

/**
 * Builds the deterministic response returned by the local mock provider.
 *
 * @author RollW
 */
internal class MockModelResponse private constructor() {

    companion object {

        fun build(
            connection: AiModelConnection.Mock,
            request: ChatRequest,
        ): ChatResponse {
            val normalizedModelName = connection.modelName.trim().ifEmpty { AiModelConnection.Mock.PROVIDER_NAME }
            val responseText = connection.responseText
                ?: "Mock response from $normalizedModelName (messages=${request.messages().size})."
            return ChatResponse.builder()
                .aiMessage(AiMessage.from(responseText))
                .modelName(normalizedModelName)
                .tokenUsage(TokenUsage(connection.inputTokens, connection.outputTokens))
                .build()
        }

        fun waitForResponse(connection: AiModelConnection.Mock) {
            if (connection.responseDelayMillis == 0L) {
                return
            }
            try {
                Thread.sleep(connection.responseDelayMillis)
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IllegalStateException("Mock model response was interrupted.", error)
            }
        }
    }
}
