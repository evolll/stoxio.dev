package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * One content block within a chat message. An assistant message's content is an ordered list of
 * these blocks, representing the full trace of a turn: thinking, tool calls/results, and text.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ContentBlock(
    val type: String,
    val text: String? = null,
    val toolName: String? = null,
    val toolArgs: String? = null,
    val toolResult: String? = null,
) {

    companion object {
        const val TEXT = "text"
        const val THINKING = "thinking"
        const val TOOL_CALL = "tool_call"
        const val TOOL_RESULT = "tool_result"

        fun text(text: String): ContentBlock = ContentBlock(type = TEXT, text = text)

        fun thinking(text: String): ContentBlock = ContentBlock(type = THINKING, text = text)

        fun toolCall(toolName: String, toolArgs: String): ContentBlock =
            ContentBlock(type = TOOL_CALL, toolName = toolName, toolArgs = toolArgs)

        fun toolResult(toolName: String, toolResult: String): ContentBlock =
            ContentBlock(type = TOOL_RESULT, toolName = toolName, toolResult = toolResult)
    }
}
