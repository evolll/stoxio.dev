package com.lamprism.stoxio.agent.schedule

import com.lamprism.stoxio.agent.model.AiModelTier

/**
 * Runs an AGENT_RUN task's instruction headless (no SSE, no user attached) and returns a short
 * summary suitable for a notification. The full answer is appended as a turn to [conversationId].
 *
 * This is the seam to the headless advisor (workflow item H). The scheduling core depends only on
 * this interface; until H lands, a default implementation reports the capability as unavailable so a
 * STATIC_NOTIFY-only deployment is fully functional and an AGENT_RUN task fails cleanly rather than
 * crashing the scheduler.
 *
 * @author RollW
 */
interface TaskAgentRunner {

    /**
     * Runs [instruction] for [userId], appending the resulting turn to [conversationId] (created by
     * the caller).
     *
     * @return a [TaskAgentRunResult] with the summary to notify and token usage for accounting.
     */
    fun run(
        userId: Long,
        conversationId: String,
        instruction: String,
        tier: AiModelTier,
    ): TaskAgentRunResult
}
