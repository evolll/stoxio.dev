package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import com.lamprism.stoxio.agent.memory.UserMemoryEntity
import com.lamprism.stoxio.agent.memory.UserMemoryRepository
import com.lamprism.stoxio.agent.service.AdvisorSystemPrompt
import com.lamprism.stoxio.config.ConfigProvider
import com.lamprism.stoxio.user.PreferenceKeys
import com.lamprism.stoxio.user.UserPreferenceProvider
import com.lamprism.stoxio.user.UserProvider
import dev.langchain4j.model.input.PromptTemplate
import java.util.function.Function
import org.springframework.stereotype.Component

/**
 * Supplies the advisor's system prompt per request. Personalization variables are resolved from
 * the conversation's owning user: preferences from the KV store, memories from the agent memory
 * table.
 *
 * @author RollW
 */
@Component
class SystemPromptProvider(
    private val configProvider: ConfigProvider,
    private val conversationRepository: ConversationRepository,
    private val userMemoryRepository: UserMemoryRepository,
    private val userProvider: UserProvider,
    private val userPreferenceProvider: UserPreferenceProvider,
) : Function<Any, String> {

    override fun apply(memoryId: Any): String {
        val template = configProvider.get(AgentConfigKeys.SYSTEM_PROMPT, AdvisorSystemPrompt.TEXT)
        val userId = resolveUserId(memoryId.toString())

        val username = userId
            ?.let { runCatching { userProvider.getUser(it)?.username }.getOrNull() }
            ?: ""
        val memories = userId
            ?.let { runCatching { userMemoryRepository.listForUser(it) }.getOrNull() }
            .orEmpty()
        val prefs = userId
            ?.let { runCatching { userPreferenceProvider.getAll(it) }.getOrNull() }
            .orEmpty()

        val vars = mapOf<String, Any>(
            "username" to username,
            "preferences" to formatMemories(memories),
            "profile" to formatProfile(prefs),
        )
        return PromptTemplate.from(template).apply(vars).text()
    }

    private fun resolveUserId(conversationId: String): Long? =
        runCatching { conversationRepository.findById(conversationId).orElse(null)?.userId }
            .getOrNull()

    /**
     * Builds a lightweight Memory Index: one `name — description` line per entry. The model reads
     * this to decide which entries are relevant to the current question, then fetches the full
     * [UserMemoryEntity.content] on demand via the `recallMemory` tool. A user with many memories
     * still gets a short prompt.
     */
    private fun formatMemories(memories: List<UserMemoryEntity>): String =
        if (memories.isEmpty()) "(none recorded)"
        else memories.joinToString("\n") { "- ${it.toIndexLine()}" }

    private fun formatProfile(prefs: Map<String, String>): String {
        val parts = buildList {
            prefs[PreferenceKeys.CURRENCY]?.let { add("display currency: $it") }
            prefs[PreferenceKeys.LANGUAGE]?.let { add("language: $it") }
        }
        // risk_tolerance now lives in the Memory Index (UserMemory, type=PREFERENCE); the agent
        // retrieves it on demand via recallMemory("risk-tolerance").
        if (parts.isEmpty()) {
            return "(not set)"
        }
        return parts.joinToString("; ")
    }
}
