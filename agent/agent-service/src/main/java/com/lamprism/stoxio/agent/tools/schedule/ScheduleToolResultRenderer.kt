package com.lamprism.stoxio.agent.tools.schedule

import com.lamprism.stoxio.agent.tools.ToolResultText

/**
 * Renders scheduled-task results as model-readable text.
 *
 * Example:
 * ```
 * Scheduled task created.
 * Daily market brief | task ID: task-1 | kind: Agent analysis run [AGENT_RUN] | schedule: Cron schedule [CRON]: 0 0 9 * * * | enabled: true
 * ```
 *
 * Lists use numbered entries with the same task representation:
 * ```
 * Scheduled tasks: 1
 * 1. Daily market brief | task ID: task-1 | kind: Agent analysis run [AGENT_RUN] | schedule: Cron schedule [CRON]: 0 0 9 * * * | enabled: true
 * ```
 *
 * @author RollW
 */
object ScheduleToolResultRenderer {

    fun renderCreated(task: ScheduledTaskBrief): String = buildString {
        append("Scheduled task created.\n")
        appendTask(task)
    }

    fun renderList(tasks: List<ScheduledTaskBrief>): String {
        if (tasks.isEmpty()) {
            return "Scheduled tasks: none."
        }
        return buildString {
            append("Scheduled tasks: ")
            append(tasks.size)
            for ((index, task) in tasks.withIndex()) {
                append("\n")
                append(index + 1)
                append(". ")
                appendTask(task)
            }
        }
    }

    private fun StringBuilder.appendTask(task: ScheduledTaskBrief) {
        append(ToolResultText.inline(task.title))
        append(" | task ID: ")
        append(task.id)
        append(" | kind: ")
        append(taskKindText(task.kind))
        append(" | schedule: ")
        append(ToolResultText.inline(task.schedule))
        append(" | enabled: ")
        append(task.enabled)
        if (!task.nextFireAt.isNullOrBlank()) {
            append(" | next fire: ")
            append(task.nextFireAt)
        }
    }

    private fun taskKindText(code: String): String = when (code) {
        "STATIC_NOTIFY" -> ToolResultText.semanticCode("Static notification", code)
        "AGENT_RUN" -> ToolResultText.semanticCode("Agent analysis run", code)
        else -> code
    }
}
