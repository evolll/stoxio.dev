package com.lamprism.stoxio.agent.context

import com.lamprism.stoxio.agent.history.ChatMessage
import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ContentBlockType
import com.lamprism.stoxio.agent.history.ToolCallContentBlock

/**
 * Utilities for persisted internal context messages.
 *
 * @author RollW
 */
object InternalContextBlocks {

    fun bootstrapArguments(): String =
        """{"kind":"conversation_bootstrap","version":1}"""

    fun isContextSnapshot(message: ChatMessage): Boolean {
        return isContextSnapshot(message.content)
    }

    fun isContextSnapshot(content: ChatMessageContent): Boolean {
        val first = content.blocks.firstOrNull() as? ToolCallContentBlock ?: return false
        return first.type == ContentBlockType.TOOL_CALL &&
                first.toolName == InternalContextTool.CONTEXT_SNAPSHOT
    }
}
