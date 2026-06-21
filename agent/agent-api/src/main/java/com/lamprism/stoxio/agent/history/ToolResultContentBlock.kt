package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * The result returned to the model for a tool call.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ToolResultContentBlock(
    val toolCallId: String?,
    val toolName: String,
    val toolResult: String,
    val isError: Boolean? = null,
    override val type: ContentBlockType = ContentBlockType.TOOL_RESULT,
) : ContentBlock
