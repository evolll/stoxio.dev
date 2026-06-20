package com.lamprism.stoxio.server.web.controller.advisor.model

import jakarta.validation.constraints.NotEmpty

/**
 * Answer to a question the advisor asked via the askUser tool. Posted to the answer endpoint to
 * resume the paused conversation.
 *
 * @param askId the id of the question being answered, from the ask stream event
 * @param selectedLabels the option labels the user picked (one for a single-choice question, several
 *        for a multi-choice one)
 *
 * @author RollW
 */
data class AnswerRequest(
    @field:NotEmpty
    val selectedLabels: List<String>,
    val askId: String? = null,
)
