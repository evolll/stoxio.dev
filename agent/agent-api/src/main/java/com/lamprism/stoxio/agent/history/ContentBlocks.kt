package com.lamprism.stoxio.agent.history

/**
 * Factory methods for chat content blocks.
 *
 * @author RollW
 */
object ContentBlocks {

    fun text(text: String): TextContentBlock = TextContentBlock(text = text)

    fun thinking(text: String): ThinkingContentBlock = ThinkingContentBlock(text = text)

    fun modelContext(text: String): ModelContextContentBlock = ModelContextContentBlock(text = text)

    fun toolCall(toolCallId: String?, toolName: String, toolArgs: String): ToolCallContentBlock =
        ToolCallContentBlock(toolCallId = toolCallId, toolName = toolName, toolArgs = toolArgs)

    fun toolResult(
        toolCallId: String?,
        toolName: String,
        toolResult: String,
        isError: Boolean? = null,
    ): ToolResultContentBlock =
        ToolResultContentBlock(
            toolCallId = toolCallId,
            toolName = toolName,
            toolResult = toolResult,
            isError = isError,
        )
}
