package com.lamprism.stoxio.agent.history

/**
 * Content of a chat message as an ordered list of [ContentBlock]s.
 *
 * - User message: one text block
 * - Assistant message: thinking, tool_call/tool_result pairs, and a final text block
 *
 * @author RollW
 */
data class ChatMessageContent(
    val blocks: List<ContentBlock> = emptyList(),
) {

    companion object {

        fun userText(text: String): ChatMessageContent =
            ChatMessageContent(listOf(ContentBlocks.text(text)))

        fun assistantBlocks(blocks: List<ContentBlock>): ChatMessageContent =
            ChatMessageContent(blocks)
    }
}
