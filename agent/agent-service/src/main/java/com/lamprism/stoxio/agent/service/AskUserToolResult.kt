package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.tools.ask.AskAnswer

/**
 * Tool result persisted when the user answers a user_ask request.
 *
 * @author RollW
 */
data class AskUserToolResult(
    val answers: List<AskAnswer>,
)
