package com.lamprism.stoxio.agent.runtime

import dev.langchain4j.agent.tool.ToolExecutionRequest

/**
 * A tool call that pauses an advisor run until an external input completes it.
 *
 * @author RollW
 */
interface AdvisorRunPause {

    val toolRequest: ToolExecutionRequest

    val toolArguments: String
}
