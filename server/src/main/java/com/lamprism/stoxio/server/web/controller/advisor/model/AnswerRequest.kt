package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.tools.ask.AskAnswer
import jakarta.validation.constraints.NotEmpty

/**
 * Answers to a question batch the advisor asked via the askUser tool. Posted to the answer endpoint
 * to resume the paused conversation.
 *
 * @param askId the id of the question being answered, from the ask stream event
 * @param answers the answers for every question in the askUser batch
 *
 * @author RollW
 */
data class AnswerRequest(
    @field:NotEmpty
    val answers: List<AskAnswer>,
    val askId: String? = null,
)
