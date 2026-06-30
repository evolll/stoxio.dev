package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.service.AskUserInterruptException
import dev.langchain4j.agent.tool.ToolExecutionRequest

/**
 * Pause emitted by the user_ask tool.
 *
 * @author RollW
 */
class AskUserRunPause(
    override val toolRequest: ToolExecutionRequest,
    override val toolArguments: String,
    val ask: AskUserInterruptException,
) : AdvisorRunPause
