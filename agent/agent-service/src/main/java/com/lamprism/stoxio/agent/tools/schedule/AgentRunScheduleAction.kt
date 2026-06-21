package com.lamprism.stoxio.agent.tools.schedule

import com.fasterxml.jackson.annotation.JsonProperty
import com.lamprism.stoxio.agent.model.AiModelTier
import dev.langchain4j.model.output.structured.Description

/**
 * Runs the agent headless and appends the full answer to the task conversation thread.
 *
 * @author RollW
 */
class AgentRunScheduleAction {

    @field:Description("Instruction the agent should carry out each time the task fires.")
    var instruction: String = ""

    @field:Description("Optional model tier. Omit to use FREE.")
    @field:JsonProperty(required = false)
    var tier: AiModelTier? = null
}
