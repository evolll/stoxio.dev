package com.lamprism.stoxio.agent.tools.schedule

import com.fasterxml.jackson.annotation.JsonInclude
import dev.langchain4j.model.output.structured.Description

/**
 * One-of wrapper for the action executed when a scheduled task fires.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
class ScheduleTaskAction {

    @field:Description("Use to push pre-written notification text without running the model.")
    var staticNotify: StaticNotifyScheduleAction? = null

    @field:Description("Use to run the agent headless and append the answer to a task thread.")
    var agentRun: AgentRunScheduleAction? = null
}
