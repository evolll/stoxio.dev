package com.lamprism.stoxio.agent.history

/**
 * Content of a chat message as an ordered list of [ContentBlock]s.
 *
 * - User message: one text block plus optional model-only context blocks
 * - Assistant message: thinking, tool_call/tool_result pairs, and a final text block
 *
 * @author RollW
 */
data class ChatMessageContent(
    val blocks: List<ContentBlock> = emptyList(),
) {

    companion object {

        fun userText(text: String, modelContext: String? = null): ChatMessageContent {
            val blocks = mutableListOf<ContentBlock>(ContentBlocks.text(text))
            if (!modelContext.isNullOrBlank()) {
                blocks.add(ContentBlocks.modelContext(modelContext.trim()))
            }
            return ChatMessageContent(blocks)
        }

        fun assistantBlocks(blocks: List<ContentBlock>): ChatMessageContent =
            ChatMessageContent(blocks)
    }
}
