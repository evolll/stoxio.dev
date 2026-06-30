package com.lamprism.stoxio.agent.tools.ask

import com.lamprism.stoxio.agent.tools.AdvisorTool
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import org.springframework.stereotype.Component

/**
 * Lets the model ask the user one or more structured questions and pause for the answer.
 *
 * Strong typing on purpose: [questions] contains [AskQuestion] values, so langchain4j reflects a
 * precise JSON schema and the model fills structured fields instead of hand-writing JSON.
 *
 * The method body is never executed. The durable advisor runner intercepts this tool call, persists it
 * as an unanswered tool call, emits the question batch, and stops the run. The user's answer arrives
 * later as this call's tool result. The body exists only so the tool is registered and schema-generated;
 * it throws defensively in case it is ever reached.
 *
 * @author RollW
 */
@Component
class AskUserTool : AdvisorTool {

    @Tool(
        name = AskUserTool.NAME,
        value = [
            "Ask the user one or more structured questions and stop. Each question can be SINGLE, MULTI, or TEXT. Use only when the answers would genuinely change your analysis, for example risk tolerance, time horizon, or which of several instruments. Do not use it for things you can look up with other tools.",
        ],
    )
    fun ask(
        @P(
            name = "questions",
            description = "Questions to show together; keep the batch short and necessary."
        ) questions: List<AskQuestion>,
    ): Nothing {
        throw IllegalStateException("user_ask is intercepted before execution and must never run")
    }

    companion object {

        /**
         * Tool name as the model sees it; the streaming pipeline matches on this to intercept.
         */
        const val NAME = "user_ask"
        const val LEGACY_NAME = "askUser"
    }
}
