package com.lamprism.stoxio.agent.tools.schedule

/**
 * Tool result describing a scheduled task in terms the model can relay to the user. A compact,
 * LLM-friendly projection of the task (no internal ids beyond the handle needed to cancel it).
 *
 * @author RollW
 */
data class ScheduledTaskBrief(
    val id: String,
    val title: String,
    val enabled: Boolean,
    val kind: String,
    val schedule: String,
    val nextFireAt: String?,
)
