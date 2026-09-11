package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskAgentRunResult
import com.lamprism.stoxio.agent.schedule.TaskAgentRunner
import com.lamprism.stoxio.agent.schedule.TaskAgentUnavailableException

/**
 * Fallback [TaskAgentRunner] used when the headless advisor is not available in a standalone
 * scheduling deployment. Reports the capability as unavailable with a domain exception, so the
 * executor can fail the task cleanly.
 *
 * @author RollW
 */
class UnavailableTaskAgentRunner : TaskAgentRunner {

    override fun run(
        userId: Long,
        conversationId: String,
        instruction: String,
        modelResourceId: String,
    ): TaskAgentRunResult =
        throw TaskAgentUnavailableException(
            "AGENT_RUN tasks are not available: no headless advisor is wired yet.",
        )
}
