package com.lamprism.stoxio.agent.tools.schedule

import dev.langchain4j.model.output.structured.Description

/**
 * Structured input for creating a scheduled task from an agent tool call.
 *
 * @author RollW
 */
class ScheduleTaskRequest {

    @field:Description("Short title shown in the user's task list.")
    var title: String = ""

    @field:Description("When the task fires. Combine this with action to express reminders, briefs, and alerts.")
    var trigger: ScheduleTaskTrigger = ScheduleTaskTrigger()

    @field:Description("What happens when the task fires: push a fixed notification or run the agent headless.")
    var action: ScheduleTaskAction = ScheduleTaskAction()

    @field:Description("Optional extra delivery channels. Only EMAIL is supported; SYSTEM_MESSAGE is always retained.")
    var channels: List<String> = emptyList()
}
