package com.lamprism.stoxio.agent.schedule

/**
 * What a [ScheduledAgentTask] does when it fires.
 *
 * - [STATIC_NOTIFY]: pushes pre-stored text. Zero LLM cost: the content is fixed at creation time,
 *   so firing is just a delivery. A plain reminder or a basic price alert.
 * - [AGENT_RUN]: runs the agent headless with a stored instruction, appends the result as a turn to
 *   the task's conversation thread, then delivers. Costs tokens. A daily brief or an analyse-on-
 *   trigger task.
 *
 * @author RollW
 */
enum class TaskActionType {
    STATIC_NOTIFY,
    AGENT_RUN,
}
