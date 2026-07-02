package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.tools.ask.AskQuestion

/**
 * Tool request arguments emitted by a user_ask call.
 *
 * @author RollW
 */
data class AskUserToolRequest(
    val questions: List<AskQuestion> = emptyList(),
)
