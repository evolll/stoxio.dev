package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.context.InternalContextBlocks
import com.lamprism.stoxio.agent.context.InternalContextTool
import com.lamprism.stoxio.agent.context.UserContextSnapshotProvider
import com.lamprism.stoxio.agent.credit.AiCreditInvocationSource
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.memory.ModelToolResultRenderer
import com.lamprism.stoxio.agent.model.AiModelProvider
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
    private val conversationWriter: ConversationWriter,
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val modelToolResultRenderer: ModelToolResultRenderer,
    private val compactor: ConversationCompactor,
    private val runtimeModelContextRenderer: RuntimeModelContextRenderer,
    private val userContextSnapshotProvider: UserContextSnapshotProvider,
    private val aiModelProvider: AiModelProvider,
    private val postTurnHooks: List<PostTurnHook>,
    private val objectMapper: ObjectMapper,
) {

    fun adviseStreaming(
        userId: Long,
        question: String,
        conversationId: String?,
        context: String?,
        modelResourceId: String,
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
        aiModelProvider.requireEnabled(modelResourceId)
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
        val userMessageId = conversationWriter.appendUser(
            conversationId = conversation,
            text = question,
            parentMessageId = parentMessageId,
            modelContext = runtimeModelContextRenderer.render(context),
        ).id
        // The memory window was just recomputed by appendUser; drop the cached langchain window so the
        // model rebuilds from the current active path (excludes any edited-away branch).
        chatMemoryStore.evict(conversation)
        // Hybrid compaction: if the previous turn already exceeded the hard token limit, compact now
        // (synchronously) so THIS turn is not sent over the model's context window. Best effort: if it
        // cannot run (an async compaction is mid-flight, or data is insufficient) the turn proceeds and
        // the message-count backstop guards against a truly unbounded window.
        runCatching { compactor.compactNowIfOverHardLimit(conversation, modelResourceId) }
        advisorRuntime.run(
            userId = userId,
            conversationId = conversation,
            parentUserMessageId = userMessageId,
            modelResourceId = modelResourceId,
            invocationSource = AiCreditInvocationSource.CHAT,
            callbacks = object : AdvisorRunCallbacks {
                override fun cancellation(): Boolean = cancellation()

                override fun onToken(token: String) = onToken(token)

                override fun onThinking(text: String) = onThinking(text)

                override fun onToolStart(name: String, args: String) = onToolStart(name, args)

                override fun onToolEnd(name: String, resultPreview: String) = onToolEnd(name, resultPreview)

                override fun onPause(pause: AdvisorRunPause) {
                    val ask = (pause as? AskUserRunPause)?.ask
                        ?: return onError(IllegalStateException("Unsupported advisor pause: ${pause.toolRequest.name()}"))
                    onAsk(ask)
                    onComplete(conversation, null)
                }

                override fun onComplete(metadata: ChatMessageMetadata?, answerText: String) {
                    val turnContext = PostTurnContext(
                        userId = userId,
                        conversationId = conversation,
                        isNewConversation = isNewConversation,
                        question = question,
                        answerText = answerText,
                        metadata = metadata,
                        modelResourceId = modelResourceId,
                    )
                    postTurnHooks.forEach { hook ->
                        runCatching { hook.onTurnComplete(turnContext) }
                    }
                    onComplete(conversation, metadata)
                }

                override fun onError(error: Throwable) = onError(error)
            },
        )
    }

    fun answerAskStreaming(
        userId: Long,
        conversationId: String,
        askId: String?,
        answers: List<AskAnswer>,
        modelResourceId: String,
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
        aiModelProvider.requireEnabled(modelResourceId)
        onConversationReady(conversationId)
        val toolResult = objectMapper.writeValueAsString(AskUserToolResult(answers))
        if (!appendAskResult(conversationId, askId, toolResult)) {
            onError(IllegalStateException("No pending user_ask tool call was found for this conversation."))
            return
        }
        chatMemoryStore.evict(conversationId)
        advisorRuntime.run(
            userId = userId,
            conversationId = conversationId,
            parentUserMessageId = null,
            modelResourceId = modelResourceId,
            invocationSource = AiCreditInvocationSource.ASK_USER,
            callbacks = object : AdvisorRunCallbacks {
                override fun cancellation(): Boolean = cancellation()

                override fun onToken(token: String) = onToken(token)

                override fun onThinking(text: String) = onThinking(text)

                override fun onToolStart(name: String, args: String) = onToolStart(name, args)

                override fun onToolEnd(name: String, resultPreview: String) = onToolEnd(name, resultPreview)

                override fun onPause(pause: AdvisorRunPause) {
                    val ask = (pause as? AskUserRunPause)?.ask
                        ?: return onError(IllegalStateException("Unsupported advisor pause: ${pause.toolRequest.name()}"))
                    onAsk(ask)
                    onComplete(conversationId, null)
                }

                override fun onComplete(metadata: ChatMessageMetadata?, answerText: String) {
                    val turnContext = PostTurnContext(
                        userId = userId,
                        conversationId = conversationId,
                        isNewConversation = false,
                        question = modelToolResultRenderer.render(AskUserTool.NAME, toolResult),
                        answerText = answerText,
                        metadata = metadata,
                        modelResourceId = modelResourceId,
                    )
                    postTurnHooks.forEach { hook ->
                        runCatching { hook.onTurnComplete(turnContext) }
                    }
                    onComplete(conversationId, metadata)
                }

                override fun onError(error: Throwable) = onError(error)
            },
        )
    }

    // A new conversation starts with an empty title (the client renders a placeholder); the real title
    // is generated from the first exchange once the turn completes, so it never overwrites a later
    // manual rename and reads better than a truncated first question.
    private fun ensureConversation(userId: Long, conversationId: String?): String =
        conversationId ?: startConversationWithBootstrap(userId)

    private fun startConversationWithBootstrap(userId: Long): String {
        val conversationId = conversationWriter.startConversation(userId, "").id
        val snapshot = userContextSnapshotProvider.bootstrap(userId)
        conversationWriter.appendInternalToolResult(
            conversationId = conversationId,
            toolName = InternalContextTool.CONTEXT_SNAPSHOT,
            toolArguments = InternalContextBlocks.bootstrapArguments(),
            toolResult = objectMapper.writeValueAsString(snapshot),
        )
        return conversationId
    }

    private fun appendAskResult(
        conversationId: String,
        askId: String?,
        toolResult: String,
    ): Boolean {
        if (conversationWriter.appendToolResult(conversationId, AskUserTool.NAME, askId, toolResult)) {
            return true
        }
        return conversationWriter.appendToolResult(conversationId, AskUserTool.LEGACY_NAME, askId, toolResult)
    }

}
