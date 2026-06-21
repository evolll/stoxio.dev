package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ChatMessageStatus
import com.lamprism.stoxio.agent.history.ContentBlock
import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.tools.ask.AskAnswer
import com.lamprism.stoxio.agent.tools.ask.AskInputType
import com.lamprism.stoxio.agent.tools.ask.AskOption
import com.lamprism.stoxio.agent.tools.ask.AskQuestion
import com.lamprism.stoxio.agent.tools.ask.AskUserTool
import com.lamprism.stoxio.common.id.IdentifierGenerator
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Service
class AdvisoryService(
    private val streamingAdvisors: Map<AiModelTier, StreamingInvestmentAdvisor>,
    private val continuationStreamer: AdvisorContinuationStreamer,
    private val conversationHistory: ConversationHistory,
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val compactor: ConversationCompactor,
    private val postTurnHooks: List<PostTurnHook>,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
) {

    fun adviseStreaming(
        userId: Long,
        question: String,
        conversationId: String?,
        context: String?,
        tier: AiModelTier = AiModelTier.FREE,
        parentMessageId: String? = null,
        cancellation: () -> Boolean,
        onConversationReady: (conversationId: String) -> Unit,
        onToken: (String) -> Unit,
        onThinking: (String) -> Unit,
        onToolStart: (name: String, args: String) -> Unit,
        onToolEnd: (name: String, resultPreview: String) -> Unit,
        onComplete: (conversationId: String, metadata: ChatMessageMetadata?) -> Unit,
        onAsk: (ask: AskUserInterruptException) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        // A brand-new conversation (no id supplied) gets an auto-generated title from its first
        // exchange once this turn completes.
        val isNewConversation = conversationId == null
        val conversation = ensureConversation(userId, conversationId)
        // Tell the caller the conversation id up front, before any generation, so a client that
        // disconnects mid-stream can still reconnect to (or refresh into) the right conversation: the
        // backend persists regardless of the SSE connection, but the client needs the id to find it.
        onConversationReady(conversation)
        // Append the user message. A non-null parentMessageId means this is an edit: the new version
        // branches off that parent and appendUser drops the old sibling subtree out of the window
        // BEFORE generation, so the model never sees the edited-away version. A null parent extends the
        // active path (a normal next turn). Keep the user row's id so an aborted turn can be rolled back.
        val userMessageId = conversationHistory.appendUser(conversation, question, parentMessageId).id
        // The memory window was just recomputed by appendUser; drop the cached langchain window so the
        // model rebuilds from the current active path (excludes any edited-away branch).
        chatMemoryStore.evict(conversation)
        // Hybrid compaction: if the previous turn already exceeded the hard token limit, compact now
        // (synchronously) so THIS turn is not sent over the model's context window. Best effort: if it
        // cannot run (an async compaction is mid-flight, or data is insufficient) the turn proceeds and
        // the message-count backstop guards against a truly unbounded window.
        runCatching { compactor.compactNowIfOverHardLimit(conversation, tier) }
        val input = buildInput(question, context)

        // Ordered segments of the assistant turn, captured in the order events arrive so thinking,
        // tool calls, and text are stored (and later replayed) exactly as the model interleaved
        // them, with no grouping by kind. Consecutive thinking or text chunks merge onto the open
        // segment of the same kind; a tool call opens a new segment that its result later fills in.
        val segments = mutableListOf<TurnSegment>()

        fun appendThinking(text: String) {
            val last = segments.lastOrNull()
            if (last is TurnSegment.Thinking) {
                last.text.append(text)
            } else {
                segments.add(TurnSegment.Thinking(StringBuilder(text)))
            }
        }

        fun appendText(text: String) {
            val last = segments.lastOrNull()
            if (last is TurnSegment.Text) {
                last.text.append(text)
            } else {
                segments.add(TurnSegment.Text(StringBuilder(text)))
            }
        }

        // Assembles the assistant turn from the ordered segments. Shared by the normal completion path
        // and the error path so an interrupted turn is stored in the same block shape and order.
        fun buildBlocks(): List<ContentBlock> {
            val blocks = mutableListOf<ContentBlock>()
            for (segment in segments) {
                when (segment) {
                    is TurnSegment.Thinking -> {
                        val text = segment.text.toString()
                        if (text.isNotEmpty()) {
                            blocks.add(ContentBlock.thinking(text))
                        }
                    }
                    is TurnSegment.Text -> {
                        val text = segment.text.toString()
                        if (text.isNotEmpty()) {
                            blocks.add(ContentBlock.text(text))
                        }
                    }
                    is TurnSegment.Tool -> {
                        blocks.add(ContentBlock.toolCall(segment.name, segment.args))
                        blocks.add(ContentBlock.toolResult(segment.name, segment.result ?: ""))
                    }
                }
            }
            return blocks
        }

        streamingAdvisors[tier]!!.advise(conversation, input)
            .onPartialResponse { chunk ->
                if (cancellation()) {
                    return@onPartialResponse
                }
                appendText(chunk)
                onToken(chunk)
            }
            .onPartialThinking { partial ->
                if (cancellation()) {
                    return@onPartialThinking
                }
                appendThinking(partial.text())
                onThinking(partial.text())
            }
            .beforeToolExecution { before ->
                // The decisive cancellation checkpoint: throwing here prevents this tool from running
                // and unwinds the tool-calling loop before any further model round-trip, so a stopped
                // turn does not keep burning tool calls and tokens. The library routes this to onError.
                if (cancellation()) {
                    throw GenerationCancelledException()
                }
                val name = before.request().name()
                val args = before.request().arguments()
                // askUser is a pause-for-input tool, not a normal one: intercept it here (a throw from
                // the tool body would be swallowed into a tool result by the executor). Emit the
                // question batch and unwind the loop so the model cannot continue past it; the turn is
                // persisted with a trailing askUser tool_call and resumed after the user's answers are
                // appended as that call's tool_result. Done at beforeToolExecution, the proven
                // interrupt point, so the askUser tool body never runs.
                if (name == AskUserTool.NAME) {
                    throw buildAskInterrupt(args)
                }
                segments.add(TurnSegment.Tool(name, args))
                onToolStart(name, args)
            }
            .onToolExecuted { executed ->
                val name = executed.request().name()
                val result = executed.result()
                // Fill the most recent still-open tool segment for this name, so interleaved calls to
                // the same tool match their own results.
                segments.lastOrNull { it is TurnSegment.Tool && it.name == name && it.result == null }
                    ?.let { (it as TurnSegment.Tool).result = result }
                onToolEnd(name, truncatePreview(result))
            }
            .onCompleteResponse { response ->
                val metadata = response.tokenUsage()?.let {
                    ChatMessageMetadata(
                        inputTokens = it.inputTokenCount(),
                        outputTokens = it.outputTokenCount(),
                        totalTokens = it.totalTokenCount(),
                    )
                }
                conversationHistory.appendAssistant(
                    conversation,
                    userMessageId,
                    ChatMessageContent.assistantBlocks(buildBlocks()),
                    metadata,
                )
                chatMemoryStore.evict(conversation)
                // Run post-turn side effects (title generation, compaction, future hooks). Each hook is
                // best effort and offloads its own slow work, so this does not delay completion.
                val answerText = segments.filterIsInstance<TurnSegment.Text>()
                    .joinToString("") { it.text.toString() }
                val turnContext = PostTurnContext(
                    userId = userId,
                    conversationId = conversation,
                    isNewConversation = isNewConversation,
                    question = question,
                    answerText = answerText,
                    metadata = metadata,
                    tier = tier,
                )
                postTurnHooks.forEach { hook ->
                    runCatching { hook.onTurnComplete(turnContext) }
                }
                onComplete(conversation, metadata)
            }
            .onError { error ->
                if (error is AskUserInterruptException) {
                    // The model asked the user a question batch: this is a normal, complete turn whose
                    // last block is the askUser tool_call. Persist it ACTIVE and finish the stream
                    // cleanly; the user's answers are appended later as that call's tool_result.
                    val blocks = buildBlocks() +
                        ContentBlock.toolCall(AskUserTool.NAME, askArgs(error))
                    conversationHistory.appendAssistant(
                        conversation,
                        userMessageId,
                        ChatMessageContent.assistantBlocks(blocks),
                    )
                    chatMemoryStore.evict(conversation)
                    onAsk(error)
                    onComplete(conversation, null)
                    return@onError
                }
                if (error is GenerationCancelledException || cancellation()) {
                    // User stopped the turn: roll it back. The user row is soft-marked aborted (kept
                    // for audit, hidden from transcript and memory), and any partial answer is stored
                    // as an aborted assistant row: audited but never shown nor sent to the model.
                    val blocks = buildBlocks()
                    if (blocks.isNotEmpty()) {
                        conversationHistory.appendAssistant(
                            conversation,
                            userMessageId,
                            ChatMessageContent.assistantBlocks(blocks),
                            ChatMessageMetadata(incomplete = true),
                            ChatMessageStatus.ABORTED,
                        )
                    }
                    conversationHistory.markAborted(listOf(userMessageId))
                    chatMemoryStore.evict(conversation)
                    onComplete(conversation, null)
                    return@onError
                }
                // Persist whatever was generated before the failure so an interrupted turn is not lost
                // (the user row already exists; dropping the partial answer would leave a dangling
                // question with no reply). Skip an empty turn so a failure before any output adds no
                // empty row. Persist before evict so the rebuilt memory window includes this turn.
                val blocks = buildBlocks()
                if (blocks.isNotEmpty()) {
                    conversationHistory.appendAssistant(
                        conversation,
                        userMessageId,
                        ChatMessageContent.assistantBlocks(blocks),
                        ChatMessageMetadata(incomplete = true),
                    )
                }
                chatMemoryStore.evict(conversation)
                onError(error)
            }
            .start()
    }

    fun answerAskStreaming(
        userId: Long,
        conversationId: String,
        askId: String?,
        answers: List<AskAnswer>,
        tier: AiModelTier = AiModelTier.FREE,
        cancellation: () -> Boolean,
        onConversationReady: (conversationId: String) -> Unit,
        onToken: (String) -> Unit,
        onThinking: (String) -> Unit,
        onToolStart: (name: String, args: String) -> Unit,
        onToolEnd: (name: String, resultPreview: String) -> Unit,
        onComplete: (conversationId: String, metadata: ChatMessageMetadata?) -> Unit,
        onAsk: (ask: AskUserInterruptException) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        onConversationReady(conversationId)
        val toolResult = objectMapper.writeValueAsString(mapOf("answers" to answers))
        if (!conversationHistory.appendToolResult(conversationId, AskUserTool.NAME, askId, toolResult)) {
            onError(IllegalStateException("No pending askUser tool call was found for this conversation."))
            return
        }
        chatMemoryStore.evict(conversationId)
        val segments = mutableListOf<TurnSegment>()

        fun appendThinking(text: String) {
            val last = segments.lastOrNull()
            if (last is TurnSegment.Thinking) {
                last.text.append(text)
            } else {
                segments.add(TurnSegment.Thinking(StringBuilder(text)))
            }
        }

        fun appendText(text: String) {
            val last = segments.lastOrNull()
            if (last is TurnSegment.Text) {
                last.text.append(text)
            } else {
                segments.add(TurnSegment.Text(StringBuilder(text)))
            }
        }

        continuationStreamer.stream(
            conversationId = conversationId,
            tier = tier,
            onToken = token@{ chunk ->
                if (cancellation()) {
                    return@token
                }
                appendText(chunk)
                onToken(chunk)
            },
            onThinking = thinking@{ thinking ->
                if (cancellation()) {
                    return@thinking
                }
                appendThinking(thinking)
                onThinking(thinking)
            },
            onComplete = complete@{ response ->
                val metadata = response.tokenUsage()?.let {
                    ChatMessageMetadata(
                        inputTokens = it.inputTokenCount(),
                        outputTokens = it.outputTokenCount(),
                        totalTokens = it.totalTokenCount(),
                    )
                }
                val blocks = blocksOf(segments)
                if (cancellation()) {
                    if (blocks.isNotEmpty()) {
                        conversationHistory.appendAssistantBlocks(
                            conversationId,
                            blocks,
                            ChatMessageMetadata(incomplete = true),
                        )
                    }
                    chatMemoryStore.evict(conversationId)
                    onComplete(conversationId, null)
                    return@complete
                }
                conversationHistory.appendAssistantBlocks(conversationId, blocks, metadata)
                chatMemoryStore.evict(conversationId)
                val answerText = segments.filterIsInstance<TurnSegment.Text>()
                    .joinToString("") { it.text.toString() }
                val turnContext = PostTurnContext(
                    userId = userId,
                    conversationId = conversationId,
                    isNewConversation = false,
                    question = toolResult,
                    answerText = answerText,
                    metadata = metadata,
                    tier = tier,
                )
                postTurnHooks.forEach { hook ->
                    runCatching { hook.onTurnComplete(turnContext) }
                }
                onComplete(conversationId, metadata)
            },
            onError = failure@{ error ->
                if (error is GenerationCancelledException || cancellation()) {
                    val blocks = blocksOf(segments)
                    if (blocks.isNotEmpty()) {
                        conversationHistory.appendAssistantBlocks(
                            conversationId,
                            blocks,
                            ChatMessageMetadata(incomplete = true),
                        )
                    }
                    chatMemoryStore.evict(conversationId)
                    onComplete(conversationId, null)
                    return@failure
                }
                val blocks = blocksOf(segments)
                if (blocks.isNotEmpty()) {
                    conversationHistory.appendAssistantBlocks(
                        conversationId,
                        blocks,
                        ChatMessageMetadata(incomplete = true),
                    )
                }
                chatMemoryStore.evict(conversationId)
                onError(error)
            },
        )
    }

    // A new conversation starts with an empty title (the client renders a placeholder); the real title
    // is generated from the first exchange once the turn completes, so it never overwrites a later
    // manual rename and reads better than a truncated first question.
    private fun ensureConversation(userId: Long, conversationId: String?): String =
        conversationId
            ?: conversationHistory.startConversation(userId, "").id

    private fun buildInput(question: String, context: String?): String {
        if (context.isNullOrBlank()) {
            return question
        }
        return "Context the user is viewing: ${context.trim()}\n\nQuestion: $question"
    }

    private fun truncatePreview(result: String): String =
        if (result.length <= PREVIEW_MAX_LENGTH) result else result.take(PREVIEW_MAX_LENGTH)

    // Parses the askUser tool-call arguments into the interrupt that pauses the turn, stamping a fresh
    // askId that ties the emitted questions, the stored tool_call, and the eventual answers together.
    private fun buildAskInterrupt(args: String): AskUserInterruptException {
        val node = objectMapper.readTree(args)
        val questions = node.path("questions")
            .takeIf { it.isArray }
            ?.mapNotNull { questionNode -> parseQuestion(questionNode) }
            .orEmpty()
        if (questions.isEmpty()) {
            throw IllegalArgumentException("askUser requires at least one question.")
        }
        return AskUserInterruptException(
            askId = identifierGenerator.nextId(),
            questions = questions,
        )
    }

    private fun parseQuestion(node: JsonNode): AskQuestion? {
        val question = node.path("question").asString("")
        if (question.isBlank()) {
            return null
        }
        return AskQuestion().apply {
            id = node.path("id").asString("").ifBlank { "question" }
            this.question = question
            inputType = parseInputType(node.path("inputType").asString(AskInputType.SINGLE.name))
            options = parseOptions(node.path("options"))
            allowCustom = node.path("allowCustom").asBoolean(false)
            val placeholderNode = node.path("placeholder")
            placeholder = if (placeholderNode.isMissingNode || placeholderNode.isNull) null else placeholderNode.asString()
        }
    }

    private fun parseOptions(node: JsonNode): List<AskOption> =
        if (!node.isArray) {
            emptyList()
        } else {
            node.mapNotNull { option ->
                val label = option.path("label").asString("")
                if (label.isEmpty()) {
                    null
                } else {
                    val description = option.path("description")
                    AskOption().apply {
                        this.label = label
                        this.description = if (description.isMissingNode || description.isNull) null else description.asString()
                    }
                }
            }
        }

    private fun parseInputType(value: String): AskInputType =
        runCatching { AskInputType.valueOf(value.trim().uppercase()) }.getOrDefault(AskInputType.SINGLE)

    // The args stored on the persisted askUser tool_call block: the full question payload plus the
    // askId, so the transcript can re-render the question and a later answer can be paired to it.
    private fun askArgs(ask: AskUserInterruptException): String =
        objectMapper.writeValueAsString(
            mapOf(
                "askId" to ask.askId,
                "questions" to ask.questions,
            ),
        )

    private fun blocksOf(segments: List<TurnSegment>): List<ContentBlock> {
        val blocks = mutableListOf<ContentBlock>()
        for (segment in segments) {
            when (segment) {
                is TurnSegment.Thinking -> {
                    val text = segment.text.toString()
                    if (text.isNotEmpty()) {
                        blocks.add(ContentBlock.thinking(text))
                    }
                }
                is TurnSegment.Text -> {
                    val text = segment.text.toString()
                    if (text.isNotEmpty()) {
                        blocks.add(ContentBlock.text(text))
                    }
                }
                is TurnSegment.Tool -> {
                    blocks.add(ContentBlock.toolCall(segment.name, segment.args))
                    blocks.add(ContentBlock.toolResult(segment.name, segment.result ?: ""))
                }
            }
        }
        return blocks
    }

    companion object {
        private const val PREVIEW_MAX_LENGTH = 500
    }
}

/**
 * One segment of an assistant turn, captured in the order the model produced it. Streaming events are
 * appended to a list of these so the persisted block order mirrors the real interleaving of thinking,
 * tool calls, and text rather than grouping by kind.
 */
private sealed interface TurnSegment {

    class Thinking(val text: StringBuilder) : TurnSegment

    class Text(val text: StringBuilder) : TurnSegment

    class Tool(val name: String, val args: String, var result: String? = null) : TurnSegment
}
