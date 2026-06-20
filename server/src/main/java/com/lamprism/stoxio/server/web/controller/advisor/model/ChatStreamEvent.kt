package com.lamprism.stoxio.server.web.controller.advisor.model

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.fasterxml.jackson.annotation.JsonTypeName
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.tools.AskOption

/**
 * Unified SSE event for the chat stream. Each SSE data line carries one subtype as JSON,
 * discriminated by the "type" field.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
sealed interface ChatStreamEvent {

    @JsonTypeName("token")
    data class Token(val text: String) : ChatStreamEvent

    /**
     * Sent once, before any generation, carrying the id of the conversation this turn belongs to.
     * Lets the client store the id immediately so it can reconnect to a brand-new conversation even
     * if the stream is interrupted before the terminal [Done] event.
     */
    @JsonTypeName("conversation")
    data class Conversation(val conversationId: String) : ChatStreamEvent

    @JsonTypeName("thinking")
    data class Thinking(val text: String) : ChatStreamEvent

    @JsonTypeName("tool")
    data class Tool(
        val phase: String,
        val name: String,
        val args: String? = null,
        val resultPreview: String? = null,
    ) : ChatStreamEvent

    @JsonTypeName("done")
    @JsonInclude(JsonInclude.Include.NON_NULL)
    data class Done(
        val conversationId: String,
        val usage: ChatMessageMetadata? = null,
    ) : ChatStreamEvent

    /**
     * Sent when the model calls the askUser tool: it pauses the turn and asks the user a structured
     * question. The client renders the choices and posts the selection back to the answer endpoint,
     * which resumes the conversation. [askId] ties this question to the stored tool_call and the
     * eventual answer.
     */
    @JsonTypeName("ask")
    data class Ask(
        val askId: String,
        val question: String,
        val inputType: String,
        val options: List<AskOption>,
    ) : ChatStreamEvent

    @JsonTypeName("error")
    data class Error(val message: String) : ChatStreamEvent
}
