package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.history.ConversationHistory
import dev.langchain4j.model.chat.ChatModel
import org.springframework.stereotype.Component

/**
 * Default [ConversationTitleGenerator]: asks the chat model for a short title summarizing the first
 * exchange, then stores it. The model is instructed in English but free to answer in the user's
 * language; output is sanitized (first non-blank line, surrounding quotes stripped, length capped).
 *
 * @author RollW
 */
@Component
class ConversationTitleGeneratorImpl(
    private val chatModel: ChatModel,
    private val conversationHistory: ConversationHistory,
) : ConversationTitleGenerator {

    override fun generateAndStore(conversationId: String, question: String, answer: String) {
        val prompt = buildString {
            append(TITLE_INSTRUCTION)
            append("\n\nUser:\n")
            append(question.take(EXCERPT_MAX))
            append("\n\nAssistant:\n")
            append(answer.take(EXCERPT_MAX))
        }
        val title = sanitize(chatModel.chat(prompt))
        if (title.isNotEmpty()) {
            conversationHistory.renameConversation(conversationId, title)
        }
    }

    private fun sanitize(raw: String): String =
        raw.trim()
            .lineSequence()
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .trim()
            .trim(*QUOTE_CHARS)
            .trim()
            .take(TITLE_MAX)

    companion object {
        private const val TITLE_INSTRUCTION =
            "Generate a concise title (at most 8 words) summarizing the user's intent in this " +
                "conversation. Reply in the same language the user used. Output only the title text, " +
                "with no surrounding quotes, punctuation wrappers, or explanation."

        // Surrounding quote characters a model may wrap a title in: ASCII quotes plus common
        // full-width / CJK quotes, written as code points to keep this source ASCII-only
        // (U+201C/201D curly, U+300C/300D corner, U+300A/300B angle brackets).
        private val QUOTE_CHARS = charArrayOf(
            '"', '\'', '\u201C', '\u201D', '\u300C', '\u300D', '\u300A', '\u300B',
        )

        private const val EXCERPT_MAX = 500
        private const val TITLE_MAX = 30
    }
}
