package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.agent.schedule.TaskAgentRunResult
import com.lamprism.stoxio.agent.schedule.TaskAgentRunner
import com.lamprism.stoxio.agent.schedule.TaskAgentUnavailableException

/**
 * Fallback [TaskAgentRunner] used until the headless advisor (workflow item H) lands. Reports the
 * capability as unavailable with a domain exception, so the executor can fail the task cleanly.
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
        throw TaskAgentUnavailableException(
            "AGENT_RUN tasks are not available: no headless advisor is wired yet.",
        )
}
