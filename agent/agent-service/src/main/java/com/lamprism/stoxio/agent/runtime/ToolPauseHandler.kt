package com.lamprism.stoxio.agent.runtime

import dev.langchain4j.agent.tool.ToolExecutionRequest

/**
 * Converts a tool call into a durable pause.
 *
 * @author RollW
 */
interface ToolPauseHandler {

    val toolName: String

    fun pause(request: ToolExecutionRequest): AdvisorRunPause
}
