package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.service.AskUserInterruptException
import com.lamprism.stoxio.agent.tools.ask.AskInputType
import com.lamprism.stoxio.agent.tools.ask.AskOption
import com.lamprism.stoxio.agent.tools.ask.AskQuestion
import com.lamprism.stoxio.agent.tools.ask.AskUserTool
import com.lamprism.stoxio.common.id.IdentifierGenerator
import dev.langchain4j.agent.tool.ToolExecutionRequest
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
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
                mapOf(
                    "askId" to ask.askId,
                    "questions" to ask.questions,
                ),
            ),
            ask = ask,
        )
    }

    private fun buildAsk(args: String): AskUserInterruptException {
        val node = objectMapper.readTree(args)
        val questions = node.path("questions")
            .takeIf { it.isArray }
            ?.mapNotNull { questionNode -> parseQuestion(questionNode) }
            .orEmpty()
        if (questions.isEmpty()) {
            throw IllegalArgumentException("user_ask requires at least one question.")
        }
        return AskUserInterruptException(
            askId = identifierGenerator.nextId(),
            questions = questions,
        )
    }

    private fun parseQuestion(node: JsonNode): AskQuestion? {
        val question = node.path("question").asString("")
        if (question.isBlank()) {
            return null
        }
        return AskQuestion().apply {
            id = node.path("id").asString("").ifBlank { "question" }
            this.question = question
            inputType = parseInputType(node.path("inputType").asString(AskInputType.SINGLE.name))
            options = parseOptions(node.path("options"))
            allowCustom = node.path("allowCustom").asBoolean(false)
            val placeholderNode = node.path("placeholder")
            placeholder =
                if (placeholderNode.isMissingNode || placeholderNode.isNull) null else placeholderNode.asString()
        }
    }

    private fun parseOptions(node: JsonNode): List<AskOption> {
        if (!node.isArray) {
            return emptyList()
        }
        return node.mapNotNull { option ->
            val label = option.path("label").asString("")
            if (label.isEmpty()) {
                null
            } else {
                val description = option.path("description")
                AskOption().apply {
                    this.label = label
                    this.description =
                        if (description.isMissingNode || description.isNull) null else description.asString()
                }
            }
        }
    }

    private fun parseInputType(value: String): AskInputType =
        runCatching { AskInputType.valueOf(value.trim().uppercase()) }.getOrDefault(AskInputType.SINGLE)
}
