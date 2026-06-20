package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.schedule.TaskAgentRunResult
import com.lamprism.stoxio.agent.schedule.TaskAgentRunner

/**
 * Fallback [TaskAgentRunner] used until the headless advisor (workflow item H) lands. Reports the
 * capability as unavailable by throwing, so a STATIC_NOTIFY-only deployment is fully functional and an
 * AGENT_RUN task fails cleanly (its task is marked FAILED by the executor) rather than silently doing
 * nothing. Wired via `@ConditionalOnMissingBean` so the real runner supersedes it.
 *
 * @author RollW
 */
class UnavailableTaskAgentRunner : TaskAgentRunner {

    override fun run(
        userId: Long,
        conversationId: String,
        instruction: String,
        tier: AiModelTier,
    ): TaskAgentRunResult =
        throw UnsupportedOperationException(
            "AGENT_RUN tasks are not available: no headless advisor is wired yet.",
        )
}
