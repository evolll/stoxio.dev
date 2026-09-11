package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelExecution
import com.lamprism.stoxio.agent.model.AiModelPricing
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.data.message.UserMessage
import dev.langchain4j.model.chat.request.ChatRequest
import dev.langchain4j.model.chat.response.ChatResponse
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Test

/**
 * Verifies that the local provider returns model-shaped responses without a network delegate.
 *
 * @author RollW
 */
class MockModelTest {

    @Test
    fun `mock chat model returns deterministic token usage`() {
        val response = MockChatModel(AiModelConnection.Mock()).chat(request())

        assertEquals("Mock response from mock (messages=1).", response.aiMessage().text())
        assertEquals(AiModelConnection.Mock.DEFAULT_INPUT_TOKENS, response.tokenUsage().inputTokenCount())
        assertEquals(AiModelConnection.Mock.DEFAULT_OUTPUT_TOKENS, response.tokenUsage().outputTokenCount())
    }

    @Test
    fun `mock streaming model emits the same complete response`() {
        var partial = ""
        var complete: ChatResponse? = null
        MockStreamingChatModel(AiModelConnection.Mock()).chat(
            request(),
            object : StreamingChatResponseHandler {
                override fun onPartialResponse(partialResponse: String) {
                    partial += partialResponse
                }

                override fun onCompleteResponse(completeResponse: ChatResponse) {
                    complete = completeResponse
                }

                override fun onError(error: Throwable) {
                    throw error
                }
            },
        )

        val response = assertNotNull(complete)
        assertEquals(response.aiMessage().text(), partial)
        assertEquals(AiModelConnection.Mock.DEFAULT_INPUT_TOKENS, response.tokenUsage().inputTokenCount())
        assertEquals(AiModelConnection.Mock.DEFAULT_OUTPUT_TOKENS, response.tokenUsage().outputTokenCount())
    }

    @Test
    fun `mock connection controls response and token usage`() {
        val connection = AiModelConnection.Mock(
            inputTokens = 101,
            outputTokens = 202,
            responseText = "configured mock response",
        )
        val response = MockChatModel(connection).chat(request())

        assertEquals("configured mock response", response.aiMessage().text())
        assertEquals(101, response.tokenUsage().inputTokenCount())
        assertEquals(202, response.tokenUsage().outputTokenCount())
    }

    @Test
    fun `adapter registry routes both chat protocols to mock`() {
        val configuration = configuration()

        assertIs<MockChatModel>(AiModelAdapterRegistry.chatModel(configuration))
        assertIs<MockStreamingChatModel>(AiModelAdapterRegistry.streamingModel(configuration))
    }

    @Test
    fun `configured streaming model uses mock connection without an api key`() {
        val model = ConfiguredStreamingChatModel(
            configuration(
                AiModelConnection.Mock(
                    inputTokens = 7,
                    outputTokens = 11,
                    responseText = "configured streaming response",
                ),
            ),
        )
        var response: ChatResponse? = null

        model.chat(
            request(),
            object : StreamingChatResponseHandler {
                override fun onCompleteResponse(completeResponse: ChatResponse) {
                    response = completeResponse
                }

                override fun onError(error: Throwable) {
                    throw error
                }
            },
        )

        val completeResponse = assertNotNull(response)
        assertEquals("configured streaming response", completeResponse.aiMessage().text())
        assertEquals(7, completeResponse.tokenUsage().inputTokenCount())
        assertEquals(11, completeResponse.tokenUsage().outputTokenCount())
    }

    @Test
    fun `mock connection rejects unbounded response configuration`() {
        assertFailsWith<IllegalArgumentException> {
            AiModelConnection.Mock(
                responseDelayMillis = AiModelConnection.Mock.MAX_RESPONSE_DELAY_MILLIS + 1,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            AiModelConnection.Mock(
                responseText = "x".repeat(AiModelConnection.Mock.MAX_RESPONSE_TEXT_LENGTH + 1),
            )
        }
    }

    private fun request(): ChatRequest = ChatRequest.builder()
        .messages(UserMessage.from("hello"))
        .build()

    private fun configuration(connection: AiModelConnection.Mock = AiModelConnection.Mock()) =
        AiModelRuntimeConfiguration(
            connection = connection,
            execution = AiModelExecution(contextWindow = 128, maximumOutputTokens = 32),
            pricing = AiModelPricing(),
        )
}
