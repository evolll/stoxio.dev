package com.lamprism.stoxio.agent.tools

import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import com.lamprism.stoxio.agent.memory.MemoryEntryType
import com.lamprism.stoxio.agent.memory.UserMemoryRepository
import com.lamprism.stoxio.common.id.IdentifierGenerator
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.service.MemoryId
import org.springframework.stereotype.Component

/**
 * Lets the model manage the user's durable memory: the agent's notebook of preferences, facts, watch
 * targets, and investing style. The two-tier index pattern keeps the system prompt short (only name +
 * description per entry); the model fetches full content with [recall] only when an entry's
 * description suggests it is relevant.
 *
 * The user is resolved from the conversation (the [MemoryId] is the conversation id), matching the
 * safe pattern in [ScheduleTaskTool] — the old `@MemoryId userId: Long` never received a user id.
 *
 * @author RollW
 */
@Component
class UserMemoryAdvisorTool(
    private val repository: UserMemoryRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val conversationRepository: ConversationRepository,
) : HeadlessAdvisorTool {

    @Tool(
        "Save or update a durable memory entry for the current user. The name is a stable slug " +
            "(lowercase, kebab-case) like 'risk-tolerance'. The description is a one-line summary " +
            "shown in the prompt's memory index. The content is the full text, recalled on demand.",
    )
    fun saveMemory(
        @MemoryId conversationId: String,
        @P("Slug key, e.g. 'risk-tolerance', 'favorite-sectors'. Lowercase, kebab-case.") name: String,
        @P("One-line summary for the memory index, e.g. 'risk tolerance: aggressive'") description: String,
        @P("Full memory text, stored as-is; retrieved via recallMemory") content: String,
        @P("Kind of memory: PREFERENCE, FACT, WATCHLIST, or TRADE_STYLE") type: String,
    ): MemoryAck {
        val userId = resolveUser(conversationId)
            ?: return MemoryAck(saved = false, key = name)
        val safeName = name.trim().lowercase().replace(" ", "-").take(64)
        val entryType = resolveType(type)
        repository.upsertByName(
            id = identifierGenerator.nextId(),
            userId = userId,
            name = safeName,
            description = description.trim().take(256),
            content = content,
            type = entryType,
        )
        return MemoryAck(saved = true, key = safeName)
    }

    @Tool(
        "Fetch the full content of a memory entry by its name (the slug shown in the index). " +
            "Only call this when the entry's description line suggests it is relevant to the current " +
            "question — do not eagerly fetch every entry.",
    )
    fun recallMemory(
        @MemoryId conversationId: String,
        @P("The name (slug) of the memory entry to fetch") name: String,
    ): MemoryValue {
        val userId = resolveUser(conversationId)
            ?: return MemoryValue("", null)
        val entry = repository.findByName(userId, name.trim().lowercase())
            ?: return MemoryValue(name, null)
        return MemoryValue(name, entry.content, type = entry.type.name)
    }

    @Tool("Delete a memory entry by name (slug).")
    fun deleteMemory(
        @MemoryId conversationId: String,
        @P("The name (slug) to delete") name: String,
    ): MemoryAck {
        val userId = resolveUser(conversationId)
            ?: return MemoryAck(saved = false, key = name)
        val deleted = repository.deleteByName(userId, name.trim().lowercase())
        return MemoryAck(saved = deleted, key = name)
    }

    private fun resolveUser(conversationId: String): Long? =
        runCatching { conversationRepository.findById(conversationId).orElse(null)?.userId }
            .getOrNull()

    private fun resolveType(raw: String): MemoryEntryType =
        runCatching { MemoryEntryType.valueOf(raw.trim().uppercase()) }
            .getOrDefault(MemoryEntryType.FACT)
}
