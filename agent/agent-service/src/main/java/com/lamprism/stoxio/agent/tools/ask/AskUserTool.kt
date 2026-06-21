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
 * The method body is never executed. The call is intercepted in [com.lamprism.stoxio.agent.service]'s
 * streaming pipeline at the beforeToolExecution checkpoint, which emits the question to the client and
 * unwinds the tool-calling loop (so the model cannot continue past the question). The user's answer
 * arrives on a later turn as this call's tool result. The body exists only so the tool is registered
 * and schema-generated; it throws defensively in case it is ever reached.
 *
 * @author RollW
 */
@Component
class AskUserTool : AdvisorTool {

    @Tool(
        "Ask the user one or more structured questions and stop. Each question can be SINGLE, " +
            "MULTI, or TEXT. Use ONLY when the answers would genuinely change your analysis " +
            "(e.g. risk tolerance, time horizon, which of several instruments). Do not use it " +
            "for things you can look up with other tools.",
    )
    fun askUser(
        @P(name = "questions", description = "Questions to show together; keep the batch short and necessary.") questions: List<AskQuestion>,
    ): Nothing {
        throw IllegalStateException("askUser is intercepted before execution and must never run")
    }

    companion object {

        /**
         * Tool name as the model sees it; the streaming pipeline matches on this to intercept.
         */
        const val NAME = "askUser"
    }
}
