package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.service.AskUserInterruptException
import com.lamprism.stoxio.agent.tools.ask.AskUserTool
import com.lamprism.stoxio.common.id.IdentifierGenerator
import dev.langchain4j.agent.tool.ToolExecutionRequest
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Pause handler for user_ask.
 *
 * @author RollW
 */
@Component
class AskUserPauseHandler(
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
) : ToolPauseHandler {

    override val toolName: String = AskUserTool.NAME

    override fun pause(request: ToolExecutionRequest): AdvisorRunPause {
        val ask = buildAsk(request.arguments())
        return AskUserRunPause(
            toolRequest = request,
            toolArguments = objectMapper.writeValueAsString(
                AskUserToolArguments(
                    askId = ask.askId,
                    questions = ask.questions,
                ),
            ),
            ask = ask,
        )
    }

    private fun buildAsk(args: String): AskUserInterruptException {
        val request = objectMapper.readValue(args, AskUserToolRequest::class.java)
        val questions = request.questions.filter { question -> question.question.isNotBlank() }
        if (questions.isEmpty()) {
            throw IllegalArgumentException("user_ask requires at least one question.")
        }
        return AskUserInterruptException(
            askId = identifierGenerator.nextId(),
            questions = questions,
        )
    }
}
