package com.lamprism.stoxio.agent.history

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * A model request to execute a tool.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class ToolCallContentBlock(
    val toolCallId: String?,
    val toolName: String,
    val toolArgs: String,
    override val type: ContentBlockType = ContentBlockType.TOOL_CALL,
) : ContentBlock
