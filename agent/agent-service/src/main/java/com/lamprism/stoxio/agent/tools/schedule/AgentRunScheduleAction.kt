package com.lamprism.stoxio.agent.tools.schedule

import com.fasterxml.jackson.annotation.JsonProperty
import dev.langchain4j.model.output.structured.Description

/**
 * Runs the agent headless and appends the full answer to the task conversation thread.
 *
 * @author RollW
 */
class AgentRunScheduleAction {

    @field:Description("Instruction the agent should carry out each time the task fires.")
    var instruction: String = ""

    @field:Description("Optional AI model profile resource ID. Omit to use the current default model.")
    @field:JsonProperty(required = false)
    var modelResourceId: String? = null
}
