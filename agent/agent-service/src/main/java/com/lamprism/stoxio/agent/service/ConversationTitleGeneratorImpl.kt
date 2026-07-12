package com.lamprism.stoxio.agent.service

import com.lamprism.stoxio.agent.config.DynamicAdvisorFactory
import com.lamprism.stoxio.agent.history.ConversationOrganizer
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class ConversationTitleGeneratorImpl(
    private val conversationOrganizer: ConversationOrganizer,
    private val advisorFactory: DynamicAdvisorFactory,
) : ConversationTitleGenerator {

    override fun generateAndStore(conversationId: String, question: String, answer: String, modelResourceId: String) {
        val prompt = buildString {
            append(TITLE_INSTRUCTION)
            append("\n\nUser:\n")
            append(question.take(EXCERPT_MAX))
            append("\n\nAssistant:\n")
            append(answer.take(EXCERPT_MAX))
        }
        val title = sanitize(advisorFactory.chatModel(modelResourceId).chat(prompt))
        if (title.isNotEmpty()) {
            conversationOrganizer.renameConversation(conversationId, title)
        }
    }

    private fun sanitize(raw: String): String =
        raw.trim()
            .lineSequence()
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .trim()
            .trim(*QUOTE_CHARS)

    companion object {
        private const val TITLE_INSTRUCTION =
            "Generate a concise title (at most 8 words) summarizing the user's intent in this " +
                    "conversation. Reply in the same language the user used. Output only the title text, " +
                    "with no surrounding quotes, punctuation wrappers, or explanation."

        // Surrounding quote characters a model may wrap a title in: ASCII quotes plus common
        // full-width / CJK quotes, written as code points to keep this source ASCII-only
        // (U+201C/201D curly, U+300C/300D corner, U+300A/300B angle brackets).
        private val QUOTE_CHARS = charArrayOf(
            '"', '\'', '“', '”', '「', '」', '《', '》',
        )

        private const val EXCERPT_MAX = 500
    }
}
