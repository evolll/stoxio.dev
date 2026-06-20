package com.lamprism.stoxio.agent.schedule

/**
 * Outcome of a headless AGENT_RUN. [summary] is the short text to notify the user with; the full
 * answer already lives in the task's conversation thread. Token counts feed credit accounting.
 *
 * @author RollW
 */
data class TaskAgentRunResult(
    val summary: String,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
)
