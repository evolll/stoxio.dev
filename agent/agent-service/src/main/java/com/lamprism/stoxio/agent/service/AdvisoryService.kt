package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import org.springframework.stereotype.Service

/**
 * @author RollW
 */
@Service
class AdvisoryService(
    private val streamingAdvisor: StreamingInvestmentAdvisor,
    private val conversationHistory: ConversationHistory,
    private val chatMemoryStore: DatabaseChatMemoryStore,
) {

    fun adviseStreaming(
        userId: Long,
        question: String,
        conversationId: String?,
        context: String?,
        onToken: (String) -> Unit,
        onThinking: (String) -> Unit,
        onToolStart: (name: String, args: String) -> Unit,
        onToolEnd: (name: String, resultPreview: String) -> Unit,
        onComplete: (conversationId: String, metadata: ChatMessageMetadata?) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        val conversation = ensureConversation(userId, question, conversationId)
        conversationHistory.appendUser(conversation, question)
        val input = buildInput(question, context)

        val textBuffer = StringBuilder()
        val thinkingBuffer = StringBuilder()

        data class ToolRecord(val name: String, val args: String, var result: String? = null)
        val toolRecords = mutableListOf<ToolRecord>()

        streamingAdvisor.advise(conversation, input)
            .onPartialResponse { chunk ->
                textBuffer.append(chunk)
                onToken(chunk)
            }
            .onPartialThinking { partial ->
                thinkingBuffer.append(partial.text())
                onThinking(partial.text())
            }
            .beforeToolExecution { before ->
                val name = before.request().name()
                val args = before.request().arguments()
                toolRecords.add(ToolRecord(name, args))
                onToolStart(name, args)
            }
            .onToolExecuted { executed ->
                val name = executed.request().name()
                val result = executed.result()
                toolRecords.lastOrNull { it.name == name && it.result == null }?.result = result
                onToolEnd(name, truncatePreview(result))
            }
            .onCompleteResponse { response ->
                val blocks = mutableListOf<ContentBlock>()
                val thinking = thinkingBuffer.toString()
                if (thinking.isNotEmpty()) {
                    blocks.add(ContentBlock.thinking(thinking))
                }
                for (record in toolRecords) {
                    blocks.add(ContentBlock.toolCall(record.name, record.args))
                    blocks.add(ContentBlock.toolResult(record.name, record.result ?: ""))
                }
                val text = textBuffer.toString()
                if (text.isNotEmpty()) {
                    blocks.add(ContentBlock.text(text))
                }
                val metadata = response.tokenUsage()?.let {
                    ChatMessageMetadata(
                        inputTokens = it.inputTokenCount(),
                        outputTokens = it.outputTokenCount(),
                        totalTokens = it.totalTokenCount(),
                    )
                }
                conversationHistory.appendAssistant(
                    conversation,
                    ChatMessageContent.assistantBlocks(blocks),
                    metadata,
                )
                chatMemoryStore.evict(conversation)
                onComplete(conversation, metadata)
            }
            .onError { error ->
                chatMemoryStore.evict(conversation)
                onError(error)
            }
            .start()
    }

    private fun ensureConversation(userId: Long, question: String, conversationId: String?): String =
        conversationId
            ?: conversationHistory.startConversation(userId, question.take(TITLE_MAX_LENGTH)).id

    private fun buildInput(question: String, context: String?): String {
        if (context.isNullOrBlank()) {
            return question
        }
        return "Context the user is viewing: ${context.trim()}\n\nQuestion: $question"
    }

    private fun truncatePreview(result: String): String =
        if (result.length <= PREVIEW_MAX_LENGTH) result else result.take(PREVIEW_MAX_LENGTH)

    companion object {
        private const val TITLE_MAX_LENGTH = 60
        private const val PREVIEW_MAX_LENGTH = 500
    }
}
