package com.lamprism.stoxio.agent.tools

import com.lamprism.stoxio.agent.memory.UserMemoryRepository
import com.lamprism.stoxio.common.id.IdentifierGenerator
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.service.MemoryId
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class UserMemoryAdvisorTool(
    private val repository: UserMemoryRepository,
    private val identifierGenerator: IdentifierGenerator,
) : AdvisorTool {

    @Tool("Record a durable preference for the current user, such as risk tolerance or favourite sectors.")
    fun rememberPreference(
        @MemoryId userId: Long,
        @P("Preference key, e.g. 'risk_tolerance', 'favorite_sectors'") key: String,
        @P("Preference value, e.g. 'aggressive', 'tech,healthcare'") value: String,
    ): MemoryAck {
        val safeKey = key.take(64)
        repository.put(identifierGenerator.nextId(), userId, safeKey, value.take(256))
        return MemoryAck(saved = true, key = safeKey)
    }

    @Tool("Recall a previously recorded preference for the current user by key. Returns the value or null if absent.")
    fun recallPreference(
        @MemoryId userId: Long,
        @P("Preference key to look up") key: String,
    ): MemoryValue =
        MemoryValue(key, repository.find(userId, key)?.value)
}
