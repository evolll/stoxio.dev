package com.lamprism.stoxio.agent.memory

import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.persistence.ChatMessageEntity
import com.lamprism.stoxio.agent.history.persistence.ChatMessageRepository
import dev.langchain4j.agent.tool.ToolExecutionRequest
import dev.langchain4j.data.message.AiMessage
import dev.langchain4j.data.message.ChatMessage
import dev.langchain4j.data.message.ToolExecutionResultMessage
import dev.langchain4j.data.message.UserMessage
import dev.langchain4j.store.memory.chat.ChatMemoryStore
import java.time.Duration
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class DatabaseChatMemoryStore(
    private val repository: ChatMessageRepository,
) : ChatMemoryStore {

    private val cache = Caffeine.newBuilder()
        .expireAfterAccess(Duration.ofMinutes(10))
        .maximumSize(200)
        .build<String, List<ChatMessage>>()

    override fun getMessages(memoryId: Any): List<ChatMessage> {
        val key = memoryId.toString()
        return cache.get(key) {
            buildLangchainMessages(repository.findWindow(it))
        }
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
     * Rebuilds langchain4j messages from DB rows. Each row's content has ordered blocks:
     * - user row: one text block → UserMessage
     * - assistant row: blocks → sequence of AiMessage/ToolExecutionResultMessage
     */
    private fun buildLangchainMessages(entities: List<ChatMessageEntity>): List<ChatMessage> {
        val messages = mutableListOf<ChatMessage>()
        for (entity in entities) {
            when (entity.role) {
                ChatMessageEntity.ROLE_USER -> {
                    val text = entity.content.blocks
                        .firstOrNull { it.type == ContentBlock.TEXT }?.text.orEmpty()
                    messages.add(UserMessage.from(text))
                }
                ChatMessageEntity.ROLE_ASSISTANT -> {
                    expandAssistantBlocks(entity.content.blocks, messages)
                }
            }
        }
        return messages
    }

    /**
     * Expands assistant content blocks into the langchain4j message sequence the API expects:
     * thinking → AiMessage.thinking, tool_call → AiMessage with ToolExecutionRequest,
     * tool_result → ToolExecutionResultMessage, text → final AiMessage.
     */
    private fun expandAssistantBlocks(blocks: List<ContentBlock>, out: MutableList<ChatMessage>) {
        var thinking: String? = null
        var lastToolCallId: String? = null
        var finalText: String? = null

        for (block in blocks) {
            when (block.type) {
                ContentBlock.THINKING -> {
                    thinking = (thinking ?: "") + block.text.orEmpty()
                }
                ContentBlock.TOOL_CALL -> {
                    val callId = "${block.toolName}_${out.size}"
                    lastToolCallId = callId
                    val request = ToolExecutionRequest.builder()
                        .id(callId)
                        .name(block.toolName.orEmpty())
                        .arguments(block.toolArgs.orEmpty())
                        .build()
                    val builder = AiMessage.builder()
                        .toolExecutionRequests(listOf(request))
                    thinking?.let { builder.thinking(it) }
                    out.add(builder.build())
                    thinking = null
                }
                ContentBlock.TOOL_RESULT -> {
                    if (lastToolCallId != null) {
                        out.add(
                            ToolExecutionResultMessage.from(
                                lastToolCallId,
                                block.toolName.orEmpty(),
                                block.toolResult.orEmpty(),
                            )
                        )
                    }
                }
                ContentBlock.TEXT -> {
                    finalText = block.text
                }
            }
        }
        if (finalText != null || thinking != null) {
            val builder = AiMessage.builder().text(finalText.orEmpty())
            thinking?.let { builder.thinking(it) }
            out.add(builder.build())
        }
    }
}
