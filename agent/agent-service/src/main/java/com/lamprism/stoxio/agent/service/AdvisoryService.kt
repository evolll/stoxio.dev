package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ConversationHistory
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.runtime.AdvisorRunCallbacks
import com.lamprism.stoxio.agent.runtime.AdvisorRunPause
import com.lamprism.stoxio.agent.runtime.AdvisorRuntime
import com.lamprism.stoxio.agent.runtime.AskUserRunPause
import com.lamprism.stoxio.agent.tools.ask.AskAnswer
import com.lamprism.stoxio.agent.tools.ask.AskUserTool
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * @author RollW
 */
@Service
class AdvisoryService(
    private val advisorRuntime: AdvisorRuntime,
    private val conversationHistory: ConversationHistory,
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val compactor: ConversationCompactor,
    private val postTurnHooks: List<PostTurnHook>,
    private val objectMapper: ObjectMapper,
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
        val cancellationProbe = cancellation
        val tokenCallback = onToken
        val thinkingCallback = onThinking
        val toolStartCallback = onToolStart
        val toolEndCallback = onToolEnd
        val completeCallback = onComplete
        val askCallback = onAsk
        val errorCallback = onError
        advisorRuntime.run(
            conversationId = conversation,
            parentUserMessageId = userMessageId,
            userMessageOverride = input,
            tier = tier,
            callbacks = object : AdvisorRunCallbacks {
                override fun cancellation(): Boolean = cancellationProbe()

                override fun onToken(token: String) = tokenCallback(token)

                override fun onThinking(text: String) = thinkingCallback(text)

                override fun onToolStart(name: String, args: String) = toolStartCallback(name, args)

                override fun onToolEnd(name: String, resultPreview: String) = toolEndCallback(name, resultPreview)

                override fun onPause(pause: AdvisorRunPause) {
                    val ask = (pause as? AskUserRunPause)?.ask
                        ?: return errorCallback(IllegalStateException("Unsupported advisor pause: ${pause.toolRequest.name()}"))
                    askCallback(ask)
                    completeCallback(conversation, null)
                }

                override fun onComplete(metadata: ChatMessageMetadata?, answerText: String) {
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
                    completeCallback(conversation, metadata)
                }

                override fun onError(error: Throwable) = errorCallback(error)
            },
        )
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
        val cancellationProbe = cancellation
        val tokenCallback = onToken
        val thinkingCallback = onThinking
        val toolStartCallback = onToolStart
        val toolEndCallback = onToolEnd
        val completeCallback = onComplete
        val askCallback = onAsk
        val errorCallback = onError
        advisorRuntime.run(
            conversationId = conversationId,
            parentUserMessageId = null,
            tier = tier,
            callbacks = object : AdvisorRunCallbacks {
                override fun cancellation(): Boolean = cancellationProbe()

                override fun onToken(token: String) = tokenCallback(token)

                override fun onThinking(text: String) = thinkingCallback(text)

                override fun onToolStart(name: String, args: String) = toolStartCallback(name, args)

                override fun onToolEnd(name: String, resultPreview: String) = toolEndCallback(name, resultPreview)

                override fun onPause(pause: AdvisorRunPause) {
                    val ask = (pause as? AskUserRunPause)?.ask
                        ?: return errorCallback(IllegalStateException("Unsupported advisor pause: ${pause.toolRequest.name()}"))
                    askCallback(ask)
                    completeCallback(conversationId, null)
                }

                override fun onComplete(metadata: ChatMessageMetadata?, answerText: String) {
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
                    completeCallback(conversationId, metadata)
                }

                override fun onError(error: Throwable) = errorCallback(error)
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
}
