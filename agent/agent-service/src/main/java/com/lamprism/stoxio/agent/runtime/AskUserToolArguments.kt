package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.tools.ask.AskQuestion

/**
 * Tool arguments persisted for a paused user_ask request.
 *
 * @author RollW
 */
data class AskUserToolArguments(
    val askId: String,
    val questions: List<AskQuestion>,
)
