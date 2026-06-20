package com.lamprism.stoxio.agent.memory

import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.agent.history.ChatMessageRole
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ContentBlockType
import com.lamprism.stoxio.agent.history.persistence.ChatMessageEntity
import com.lamprism.stoxio.agent.history.persistence.ChatMessageRepository
import com.lamprism.stoxio.agent.history.persistence.ConversationSummaryRepository
import dev.langchain4j.agent.tool.ToolExecutionRequest
import dev.langchain4j.data.message.AiMessage
import dev.langchain4j.data.message.ChatMessage
import dev.langchain4j.data.message.ToolExecutionResultMessage
import dev.langchain4j.data.message.UserMessage
import dev.langchain4j.store.memory.chat.ChatMemoryStore
import java.security.MessageDigest
import java.time.Duration
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class DatabaseChatMemoryStore(
    private val repository: ChatMessageRepository,
    private val summaryRepository: ConversationSummaryRepository,
) : ChatMemoryStore {

    private val cache = Caffeine.newBuilder()
        .expireAfterAccess(Duration.ofMinutes(10))
        .maximumSize(200)
        .build<String, List<ChatMessage>>()

    override fun getMessages(memoryId: Any): List<ChatMessage> {
        val key = memoryId.toString()
        return cache.get(key) { buildWindow(it) }
    }

    override fun updateMessages(memoryId: Any, messages: List<ChatMessage>) {
        cache.put(memoryId.toString(), messages.toList())
    }

    override fun deleteMessages(memoryId: Any) {
        cache.invalidate(memoryId.toString())
        repository.clearWindow(memoryId.toString())
    }

    fun evict(memoryId: Any) {
        cache.invalidate(memoryId.toString())
    }

    /**
     * Builds the model's context for a conversation: the active-path window rows expanded to
     * langchain messages. When an active compaction summary covers a prefix of that window, and the
     * prefix still matches (anchor present and path hash unchanged), the covered rows are replaced by
     * a single leading [UserMessage] carrying the summary, followed by the retained tail. If the
     * summary no longer matches the active path (branch switch / abort), it is ignored and the full
     * window is expanded.
     */
    private fun buildWindow(conversationId: String): List<ChatMessage> {
        val window = repository.findWindow(conversationId)
        val summary = summaryRepository.findActive(conversationId)
            ?: return expandAll(window)
        val anchorIndex = window.indexOfFirst { it.id == summary.anchorMessageId }
        if (anchorIndex < 0) {
            return expandAll(window)
        }
        val prefixIds = window.subList(0, anchorIndex + 1).map { it.id }
        if (pathHash(prefixIds) != summary.coveredPathHash) {
            return expandAll(window)
        }
        val tail = window.subList(anchorIndex + 1, window.size)
        val messages = mutableListOf<ChatMessage>()
        messages.add(UserMessage.from(renderSummary(summary.summaryText)))
        messages.addAll(expandAll(tail))
        return messages
    }

    private fun renderSummary(text: String): String =
        "Summary of the earlier part of this conversation, continue from it:\n$text"

    /** Hash of the covered prefix's ordered ids; must match ConversationCompactorImpl.pathHash. */
    private fun pathHash(ids: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(ids.joinToString("|").toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(64)
    }

    /**
     * Rebuilds langchain4j messages from DB rows. Each row's content has ordered blocks:
     * - user row: one text block becomes a UserMessage
     * - assistant row: blocks become a sequence of AiMessage/ToolExecutionResultMessage
     */
    private fun expandAll(entities: List<ChatMessageEntity>): List<ChatMessage> {
        val messages = mutableListOf<ChatMessage>()
        for (entity in entities) {
            when (entity.role) {
                ChatMessageRole.USER -> {
                    val text = entity.content.blocks
                        .firstOrNull { it.type == ContentBlockType.TEXT }?.text.orEmpty()
                    messages.add(UserMessage.from(text))
                }
                ChatMessageRole.ASSISTANT -> {
                    expandAssistantBlocks(entity.content.blocks, messages)
                }
            }
        }
        return messages
    }

    /**
     * Expands assistant content blocks into the langchain4j message sequence the API expects, walking
     * the blocks in their stored (chronological) order so interleaved thinking/text/tool steps replay
     * faithfully. Pending thinking and text are buffered and flushed onto the [AiMessage] that carries
     * the next tool request, mirroring how a provider groups "the assistant's words plus the tool call
     * it then makes" into one turn; a tool result becomes a [ToolExecutionResultMessage]; any thinking
     * or text left after the last tool call becomes a final [AiMessage].
     *
     * Each tool_call block is immediately followed by its tool_result block (see AdvisoryService), so a
     * tool round-trip is one AiMessage(request) + one ToolExecutionResultMessage, matching the prior
     * behaviour while now preserving the order of text relative to tool calls.
     */
    private fun expandAssistantBlocks(blocks: List<ContentBlock>, out: MutableList<ChatMessage>) {
        val pendingThinking = StringBuilder()
        val pendingText = StringBuilder()
        var lastToolCallId: String? = null
        // The most recent tool_call that has not yet been matched by a tool_result. A pause-for-input
        // tool (askUser) leaves its call open: the user's answer arrives as a separate user message on
        // a later turn, not as a tool_result in this row. The model API still requires every tool_use
        // to be answered by a tool_result before the next message, so an open call is closed with a
        // synthesized result at the end of this row.
        var openToolCallId: String? = null
        var openToolName: String? = null

        fun hasPending(): Boolean = pendingThinking.isNotEmpty() || pendingText.isNotEmpty()

        for (block in blocks) {
            when (block.type) {
                ContentBlockType.THINKING -> {
                    pendingThinking.append(block.text.orEmpty())
                }
                ContentBlockType.TEXT -> {
                    pendingText.append(block.text.orEmpty())
                }
                ContentBlockType.TOOL_CALL -> {
                    val callId = "${block.toolName}_${out.size}"
                    lastToolCallId = callId
                    openToolCallId = callId
                    openToolName = block.toolName
                    val request = ToolExecutionRequest.builder()
                        .id(callId)
                        .name(block.toolName.orEmpty())
                        .arguments(block.toolArgs.orEmpty())
                        .build()
                    val builder = AiMessage.builder()
                        .toolExecutionRequests(listOf(request))
                    if (pendingText.isNotEmpty()) {
                        builder.text(pendingText.toString())
                    }
                    if (pendingThinking.isNotEmpty()) {
                        builder.thinking(pendingThinking.toString())
                    }
                    out.add(builder.build())
                    pendingThinking.setLength(0)
                    pendingText.setLength(0)
                }
                ContentBlockType.TOOL_RESULT -> {
                    if (lastToolCallId != null) {
                        out.add(
                            ToolExecutionResultMessage.from(
                                lastToolCallId,
                                block.toolName.orEmpty(),
                                block.toolResult.orEmpty(),
                            )
                        )
                        openToolCallId = null
                        openToolName = null
                    }
                }
            }
        }
        // Close an open tool call (askUser pausing for input) so the window never ends on an
        // unanswered tool_use; the user's actual answer follows as the next user message.
        if (openToolCallId != null) {
            out.add(
                ToolExecutionResultMessage.from(
                    openToolCallId,
                    openToolName.orEmpty(),
                    AWAITING_ANSWER_RESULT,
                )
            )
        }
        if (hasPending()) {
            val builder = AiMessage.builder().text(pendingText.toString())
            if (pendingThinking.isNotEmpty()) {
                builder.thinking(pendingThinking.toString())
            }
            out.add(builder.build())
        }
    }

    companion object {
        // Synthetic tool_result for an askUser call still awaiting the user's reply, so the rebuilt
        // window satisfies the model API's tool_use/tool_result pairing. The real answer follows as
        // the next user message.
        private const val AWAITING_ANSWER_RESULT = "The user was shown this question; their answer follows."
    }
}
