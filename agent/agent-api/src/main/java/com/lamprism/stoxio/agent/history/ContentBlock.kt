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
    val type: ContentBlockType,
    val text: String? = null,
    val toolName: String? = null,
    val toolArgs: String? = null,
    val toolResult: String? = null,
) {

    companion object {

        fun text(text: String): ContentBlock = ContentBlock(type = ContentBlockType.TEXT, text = text)

        fun thinking(text: String): ContentBlock = ContentBlock(type = ContentBlockType.THINKING, text = text)

        fun toolCall(toolName: String, toolArgs: String): ContentBlock =
            ContentBlock(type = ContentBlockType.TOOL_CALL, toolName = toolName, toolArgs = toolArgs)

        fun toolResult(toolName: String, toolResult: String): ContentBlock =
            ContentBlock(type = ContentBlockType.TOOL_RESULT, toolName = toolName, toolResult = toolResult)
    }
}
