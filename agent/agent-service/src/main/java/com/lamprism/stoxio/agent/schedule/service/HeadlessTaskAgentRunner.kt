package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.credit.AiCreditInvocationSource
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.runtime.AdvisorRunCallbacks
import com.lamprism.stoxio.agent.runtime.AdvisorRunPause
import com.lamprism.stoxio.agent.runtime.AdvisorRuntime
import com.lamprism.stoxio.agent.schedule.TaskAgentRunResult
import com.lamprism.stoxio.agent.schedule.TaskAgentRunner
import com.lamprism.stoxio.agent.service.RuntimeModelContextRenderer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import org.springframework.stereotype.Service

/**
 * Runs an AGENT_RUN task headless through the same durable streaming runtime as interactive turns.
 * The runtime persists the answer and settles one credit reservation per model request, while this
 * runner waits for the callback because scheduled execution has no SSE client.
 *
 * Supersedes the agent module's [UnavailableTaskAgentRunner] fallback (this is a real
 * [TaskAgentRunner] bean). Lives next to the scheduler so the dependency edge is agent-internal.
 *
 * No SSE, no user attached: the run is synchronous on the caller's thread, already off any request and
 * outside any transaction.
 *
 * @author RollW
 */
@Service
class HeadlessTaskAgentRunner(
    private val aiModelProvider: AiModelProvider,
    private val conversationWriter: ConversationWriter,
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val runtimeModelContextRenderer: RuntimeModelContextRenderer,
    private val advisorRuntime: AdvisorRuntime,
) : TaskAgentRunner {

    override fun run(
        userId: Long,
        conversationId: String,
        instruction: String,
        modelResourceId: String,
    ): TaskAgentRunResult {
        aiModelProvider.requireEnabled(modelResourceId)
        val userMessageId = conversationWriter.appendUser(
            conversationId = conversationId,
            text = instruction,
            modelContext = runtimeModelContextRenderer.render(),
        ).id
        chatMemoryStore.evict(conversationId)

        val result = CompletableFuture<TaskAgentRunResult>()
        try {
            advisorRuntime.run(
                userId = userId,
                conversationId = conversationId,
                parentUserMessageId = userMessageId,
                modelResourceId = modelResourceId,
                invocationSource = AiCreditInvocationSource.SCHEDULED_TASK,
                headless = true,
                callbacks = callbacks(result),
            )
        } catch (error: RuntimeException) {
            result.completeExceptionally(error)
        }
        return await(result)
    }

    private fun callbacks(result: CompletableFuture<TaskAgentRunResult>): AdvisorRunCallbacks =
        object : AdvisorRunCallbacks {
            override fun cancellation(): Boolean = false

            override fun onToken(token: String) = Unit

            override fun onThinking(text: String) = Unit

            override fun onToolStart(name: String, args: String) = Unit

            override fun onToolEnd(name: String, resultPreview: String) = Unit

            override fun onPause(pause: AdvisorRunPause) {
                result.completeExceptionally(
                    IllegalStateException("Headless advisor cannot pause for tool '${pause.toolRequest.name()}'."),
                )
            }

            override fun onComplete(metadata: ChatMessageMetadata?, answerText: String) {
                result.complete(
                    TaskAgentRunResult(
                        summary = summarize(answerText),
                        inputTokens = metadata?.inputTokens,
                        outputTokens = metadata?.outputTokens,
                    ),
                )
            }

            override fun onError(error: Throwable) {
                result.completeExceptionally(error)
            }
        }

    private fun await(result: CompletableFuture<TaskAgentRunResult>): TaskAgentRunResult = try {
        result.join()
    } catch (error: CompletionException) {
        val cause = error.cause ?: error
        if (cause is RuntimeException) {
            throw cause
        }
        throw IllegalStateException("Headless advisor run failed.", cause)
    }

    /**
     * A short, single-paragraph summary for the notification body; the full answer is in the thread.
     */
    private fun summarize(answer: String): String {
        val firstParagraph = answer.trim().substringBefore("\n\n").trim()
        val candidate = firstParagraph.ifEmpty { answer.trim() }
        return if (candidate.length <= SUMMARY_MAX_LENGTH) {
            candidate
        } else {
            candidate.take(SUMMARY_MAX_LENGTH).trimEnd() + "..."
        }
    }

    companion object {
        private const val SUMMARY_MAX_LENGTH = 280
    }
}
