package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.tools.ask.AskAnswer
import jakarta.validation.constraints.NotEmpty

/**
 * Answers to a question batch the advisor asked via the user_ask tool. Posted to the answer endpoint
 * to resume the paused conversation.
 *
 * @param answers the answers for every question in the user_ask batch
 * @param askId the id of the question being answered, from the ask stream event
 * @param modelResourceId optional model profile used to resume the paused turn
 *
 * @author RollW
 */
data class AnswerRequest(
    @field:NotEmpty
    val answers: List<AskAnswer>,
    val askId: String? = null,
    val modelResourceId: String? = null,
)
