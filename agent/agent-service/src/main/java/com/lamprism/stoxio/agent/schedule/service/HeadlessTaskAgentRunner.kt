package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.history.ChatMessageContent
import com.lamprism.stoxio.agent.history.ChatMessageMetadata
import com.lamprism.stoxio.agent.history.ContentBlocks
import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.memory.DatabaseChatMemoryStore
import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.schedule.TaskAgentRunResult
import com.lamprism.stoxio.agent.schedule.TaskAgentRunner
import com.lamprism.stoxio.agent.schedule.TaskAgentUnavailableException
import com.lamprism.stoxio.agent.service.InvestmentAdvisor
import com.lamprism.stoxio.agent.service.RuntimeModelContextRenderer
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service

/**
 * Runs an AGENT_RUN task headless: persists the instruction as a user turn, invokes the non-streaming
 * [InvestmentAdvisor] (which runs the tool loop and rebuilds its memory window from the conversation),
 * and stores the answer as the assistant turn — so a scheduled run appends to the task's thread
 * exactly like an interactive turn, and the user can open it and keep chatting.
 *
 * Supersedes the agent module's [UnavailableTaskAgentRunner] fallback (this is a real
 * [TaskAgentRunner] bean). Lives next to the scheduler so the dependency edge is agent-internal.
 *
 * No SSE, no user attached: the run is synchronous on the caller's (virtual) thread, which is the
 * scheduler's fire thread — already off any request and outside any transaction (see [TaskExecutor]).
 *
 * @author RollW
 */
@Service
class HeadlessTaskAgentRunner(
    @param:Qualifier("headlessAdvisors") private val advisors: Map<AiModelTier, InvestmentAdvisor>,
    private val conversationWriter: ConversationWriter,
    private val chatMemoryStore: DatabaseChatMemoryStore,
    private val runtimeModelContextRenderer: RuntimeModelContextRenderer,
) : TaskAgentRunner {

    private val logger = LoggerFactory.getLogger(HeadlessTaskAgentRunner::class.java)

    override fun run(
        userId: Long,
        conversationId: String,
        instruction: String,
        tier: AiModelTier,
    ): TaskAgentRunResult {
        val advisor = advisors[tier]
            ?: throw TaskAgentUnavailableException("No headless advisor configured for tier $tier.")
        val userMessageId = conversationWriter.appendUser(
            conversationId = conversationId,
            text = instruction,
            modelContext = runtimeModelContextRenderer.render(),
        ).id
        chatMemoryStore.evict(conversationId)

        val answer = advisor.advise(conversationId, instruction)

        conversationWriter.appendAssistant(
            conversationId,
            userMessageId,
            ChatMessageContent.assistantBlocks(listOf(ContentBlocks.text(answer))),
            ChatMessageMetadata(model = tier.name),
        )
        chatMemoryStore.evict(conversationId)

        return TaskAgentRunResult(summary = summarize(answer))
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
            candidate.take(SUMMARY_MAX_LENGTH).trimEnd() + "…"
        }
    }

    private fun resolveTier(modelId: String?): AiModelTier =
        modelId?.let {
            runCatching { AiModelTier.valueOf(it) }.getOrDefault(AiModelTier.FREE)
        } ?: AiModelTier.FREE

    companion object {
        private const val SUMMARY_MAX_LENGTH = 280
    }
}
