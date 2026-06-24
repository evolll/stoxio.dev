package com.lamprism.stoxio.agent.tools.memory

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.memory.MemoryEntryType
import com.lamprism.stoxio.agent.memory.UserMemoryRepository
import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.schedule.ScheduleTaskTool
import com.lamprism.stoxio.common.id.IdentifierGenerator
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolMemoryId
import org.springframework.stereotype.Component

/**
 * Lets the model manage the user's durable memory: the agent's notebook of preferences, facts, watch
 * targets, and investing style. The two-tier index pattern keeps the system prompt short (only name +
 * description per entry); the model fetches full content with [recall] only when an entry's
 * description suggests it is relevant.
 *
 * The user is resolved from the conversation (the tool memory id is the conversation id), matching
 * the safe pattern in [ScheduleTaskTool].
 *
 * @author RollW
 */
@Component
class UserMemoryAdvisorTool(
    private val repository: UserMemoryRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val conversationUserResolver: ConversationUserResolver,
) : HeadlessAdvisorTool {

    @Tool(
        "Save or update a durable memory entry for the current user. The name is a stable slug " +
                "(lowercase, kebab-case) like 'risk-tolerance'. The description is a one-line summary " +
                "shown in the prompt's memory index. The content is the full text, recalled on demand.",
    )
    fun saveMemory(
        @ToolMemoryId conversationId: String,
        @P(
            name = "name",
            description = "Slug key, e.g. 'risk-tolerance', 'favorite-sectors'. Lowercase, kebab-case."
        ) name: String,
        @P(
            name = "description",
            description = "One-line summary for the memory index, e.g. 'risk tolerance: aggressive'"
        ) description: String,
        @P(
            name = "content",
            description = "Full memory text, stored as-is; retrieved via recallMemory"
        ) content: String,
        @P(name = "type", description = "Kind of memory: PREFERENCE, FACT, WATCHLIST, or TRADE_STYLE") type: String,
    ): MemoryAck {
        val userId = conversationUserResolver.resolveUserId(conversationId)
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
        @ToolMemoryId conversationId: String,
        @P(name = "name", description = "The name (slug) of the memory entry to fetch") name: String,
    ): MemoryValue {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return MemoryValue("", null)
        val entry = repository.findByName(userId, name.trim().lowercase())
            ?: return MemoryValue(name, null)
        return MemoryValue(name, entry.content, type = entry.type.name)
    }

    @Tool("Delete a memory entry by name (slug).")
    fun deleteMemory(
        @ToolMemoryId conversationId: String,
        @P(name = "name", description = "The name (slug) to delete") name: String,
    ): MemoryAck {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return MemoryAck(saved = false, key = name)
        val deleted = repository.deleteByName(userId, name.trim().lowercase())
        return MemoryAck(saved = deleted, key = name)
    }

    private fun resolveType(raw: String): MemoryEntryType =
        runCatching { MemoryEntryType.valueOf(raw.trim().uppercase()) }
            .getOrDefault(MemoryEntryType.FACT)
}
