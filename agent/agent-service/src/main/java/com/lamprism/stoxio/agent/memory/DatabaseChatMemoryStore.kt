package com.lamprism.stoxio.agent.memory

import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.agent.context.InternalContextBlocks
import com.lamprism.stoxio.agent.history.ChatMessageRole
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ContentBlockType
import com.lamprism.stoxio.agent.history.ModelContextContentBlock
import com.lamprism.stoxio.agent.history.TextContentBlock
import com.lamprism.stoxio.agent.history.ThinkingContentBlock
import com.lamprism.stoxio.agent.history.ToolCallContentBlock
import com.lamprism.stoxio.agent.history.ToolResultContentBlock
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
    private val modelToolResultRenderer: ModelToolResultRenderer,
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

    fun getProjectedMessages(conversationId: String): List<ChatMessage> = buildWindow(conversationId)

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
        val anchorIndex = window.indexOfFirst { it.resourceId == summary.anchorMessageId }
        if (anchorIndex < 0) {
            return expandAll(window)
        }
        val prefix = window.subList(0, anchorIndex + 1)
        val prefixIds = prefix.map { it.resourceId }
        if (pathHash(prefixIds) != summary.coveredPathHash) {
            return expandAll(window)
        }
        val pinned = prefix.takeWhile { InternalContextBlocks.isContextSnapshot(it.content) }
        val tail = window.subList(anchorIndex + 1, window.size)
        val messages = mutableListOf<ChatMessage>()
        messages.addAll(expandAll(pinned))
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
     * - user row: visible text plus model-only context blocks become a UserMessage
     * - assistant row: blocks become a sequence of AiMessage/ToolExecutionResultMessage
     */
    private fun expandAll(entities: List<ChatMessageEntity>): List<ChatMessage> {
        val messages = mutableListOf<ChatMessage>()
        for (entity in entities) {
            when (entity.role) {
                ChatMessageRole.USER -> {
                    messages.add(UserMessage.from(renderUserMessage(entity.content.blocks)))
                }

                ChatMessageRole.ASSISTANT -> {
                    expandAssistantBlocks(entity.content.blocks, messages)
                }
            }
        }
        return messages
    }

    private fun renderUserMessage(blocks: List<ContentBlock>): String {
        val userText = mutableListOf<String>()
        val modelContext = mutableListOf<String>()
        for (block in blocks) {
            when (block.type) {
                ContentBlockType.TEXT -> userText.add((block as TextContentBlock).text)
                ContentBlockType.MODEL_CONTEXT -> modelContext.add((block as ModelContextContentBlock).text)
                else -> Unit
            }
        }
        val visibleText = userText.filter { it.isNotBlank() }.joinToString("\n\n")
        if (modelContext.isEmpty()) {
            return visibleText
        }
        return buildString {
            append("<stoxio_user_message>\n")
            append(escapeUserText(visibleText))
            append("\n</stoxio_user_message>")
            append("\n\n")
            append(modelContext.filter { it.isNotBlank() }.joinToString("\n\n"))
        }
    }

    private fun escapeUserText(text: String): String = buildString(text.length) {
        for (char in text) {
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                else -> append(char)
            }
        }
    }

    /**
     * Expands assistant content blocks into the langchain4j message sequence the API expects, walking
     * the blocks in their stored (chronological) order so interleaved thinking/text/tool steps replay
     * faithfully. Consecutive tool_call blocks are rebuilt as a single [AiMessage] with multiple tool
     * requests, matching the shape produced by LangChain4j and expected by provider APIs.
     */
    private fun expandAssistantBlocks(blocks: List<ContentBlock>, out: MutableList<ChatMessage>) {
        val pendingThinking = StringBuilder()
        val pendingText = StringBuilder()
        val pendingRequests = mutableListOf<ToolExecutionRequest>()
        val pendingFallbackIds = ArrayDeque<String>()

        fun hasPending(): Boolean = pendingThinking.isNotEmpty() || pendingText.isNotEmpty()

        fun flushToolCalls() {
            if (pendingRequests.isEmpty()) {
                return
            }
            val builder = AiMessage.builder()
                .toolExecutionRequests(pendingRequests.toList())
            if (pendingText.isNotEmpty()) {
                builder.text(pendingText.toString())
            }
            if (pendingThinking.isNotEmpty()) {
                builder.thinking(pendingThinking.toString())
            }
            out.add(builder.build())
            pendingRequests.clear()
            pendingThinking.setLength(0)
            pendingText.setLength(0)
        }

        fun flushText() {
            if (!hasPending()) {
                return
            }
            val builder = AiMessage.builder().text(pendingText.toString())
            if (pendingThinking.isNotEmpty()) {
                builder.thinking(pendingThinking.toString())
            }
            out.add(builder.build())
            pendingThinking.setLength(0)
            pendingText.setLength(0)
        }

        for (block in blocks) {
            when (block.type) {
                ContentBlockType.THINKING -> {
                    flushToolCalls()
                    pendingThinking.append((block as ThinkingContentBlock).text)
                }

                ContentBlockType.TEXT -> {
                    flushToolCalls()
                    pendingText.append((block as TextContentBlock).text)
                }

                ContentBlockType.TOOL_CALL -> {
                    val toolCall = block as ToolCallContentBlock
                    val callId = toolCall.toolCallId ?: "${toolCall.toolName}_${out.size}_${pendingRequests.size}"
                    pendingFallbackIds.addLast(callId)
                    val request = ToolExecutionRequest.builder()
                        .id(callId)
                        .name(toolCall.toolName)
                        .arguments(toolCall.toolArgs)
                        .build()
                    pendingRequests.add(request)
                }

                ContentBlockType.TOOL_RESULT -> {
                    flushToolCalls()
                    val toolResult = block as ToolResultContentBlock
                    val callId = toolResult.toolCallId ?: pendingFallbackIds.removeFirstOrNull()
                    if (callId != null) {
                        out.add(
                            ToolExecutionResultMessage.builder()
                                .id(callId)
                                .toolName(toolResult.toolName)
                                .text(modelToolResultRenderer.render(toolResult.toolName, toolResult.toolResult))
                                .isError(toolResult.isError)
                                .build()
                        )
                    }
                }

                ContentBlockType.MODEL_CONTEXT -> Unit
            }
        }
        flushToolCalls()
        flushText()
    }
}
