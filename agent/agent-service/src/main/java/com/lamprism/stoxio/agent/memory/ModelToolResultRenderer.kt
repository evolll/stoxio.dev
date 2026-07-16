package com.lamprism.stoxio.agent.memory

import com.lamprism.stoxio.agent.context.ConversationBootstrapSnapshot
import com.lamprism.stoxio.agent.context.InternalContextTool
import com.lamprism.stoxio.agent.service.AskUserToolResult
import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.agent.tools.ask.AskUserTool
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Projects structured internal tool results into text when rebuilding the model context.
 *
 * Example:
 * ```
 * User answers: 1
 * 1. Question ID: horizon | selected: Long term | text: Five years
 * ```
 *
 * Bootstrap snapshots are projected separately:
 * ```
 * Application context snapshot
 * Username: analyst
 * Display currency: CNY
 * Memory index: 1 entry
 * 1. risk-tolerance | type: User preference [PREFERENCE] | summary: Balanced risk tolerance
 * ```
 *
 * @author RollW
 */
@Component
class ModelToolResultRenderer(
    private val objectMapper: ObjectMapper,
) {

    fun render(toolName: String, storedResult: String): String = when (toolName) {
        InternalContextTool.CONTEXT_SNAPSHOT -> renderContextSnapshot(storedResult)
        AskUserTool.NAME, AskUserTool.LEGACY_NAME -> renderAskAnswers(storedResult)
        else -> storedResult
    }

    private fun renderContextSnapshot(storedResult: String): String = runCatching {
        val snapshot = objectMapper.readValue(storedResult, ConversationBootstrapSnapshot::class.java)
        buildString {
            append("Application context snapshot")
            append("\nSnapshot version: ")
            append(snapshot.version)
            append("\nCaptured at: ")
            append(snapshot.createdAt)
            append("\nUsername: ")
            append(ToolResultText.inline(snapshot.username))
            append("\nDisplay currency: ")
            append(snapshot.profile.displayCurrency ?: "unspecified")
            append("\nLanguage: ")
            append(snapshot.profile.language ?: "unspecified")
            append("\nMemory index: ")
            if (snapshot.memoryIndex.isEmpty()) {
                append("empty")
            } else {
                append(snapshot.memoryIndex.size)
                append(if (snapshot.memoryIndex.size == 1) " entry" else " entries")
                for ((index, entry) in snapshot.memoryIndex.withIndex()) {
                    append("\n")
                    append(index + 1)
                    append(". ")
                    append(entry.name)
                    append(" | type: ")
                    append(memoryTypeText(entry.type))
                    append(" | summary: ")
                    append(ToolResultText.inline(entry.description))
                }
            }
            append("\nContext policy: ")
            append(ToolResultText.inline(snapshot.instruction))
        }
    }.getOrElse {
        ToolResultText.unavailable("The stored application context snapshot could not be interpreted.")
    }

    private fun renderAskAnswers(storedResult: String): String = runCatching {
        val result = objectMapper.readValue(storedResult, AskUserToolResult::class.java)
        buildString {
            append("User answers: ")
            append(result.answers.size)
            for ((index, answer) in result.answers.withIndex()) {
                append("\n")
                append(index + 1)
                append(". Question ID: ")
                append(ToolResultText.inline(answer.questionId))
                if (answer.selectedLabels.isNotEmpty()) {
                    append(" | selected: ")
                    append(answer.selectedLabels.joinToString(", ") { ToolResultText.inline(it) })
                }
                if (!answer.text.isNullOrBlank()) {
                    append(" | text: ")
                    append(ToolResultText.inline(answer.text))
                }
                if (answer.selectedLabels.isEmpty() && answer.text.isNullOrBlank()) {
                    append(" | no answer supplied")
                }
            }
        }
    }.getOrElse {
        ToolResultText.failure("The stored user answers could not be interpreted.")
    }

    private fun memoryTypeText(code: String): String = when (code) {
        "PREFERENCE" -> ToolResultText.semanticCode("User preference", code)
        "FACT" -> ToolResultText.semanticCode("Durable fact", code)
        "WATCHLIST" -> ToolResultText.semanticCode("Watchlist", code)
        "TRADE_STYLE" -> ToolResultText.semanticCode("Trading style", code)
        else -> code
    }
}
