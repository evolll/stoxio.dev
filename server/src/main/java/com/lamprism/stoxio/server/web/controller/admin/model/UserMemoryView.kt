package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.agent.memory.UserMemory
import java.time.Instant

/**
 * Admin projection of a user's advisor memory entry.
 *
 * @author RollW
 */
data class UserMemoryView(
    val name: String,
    val description: String,
    val content: String,
    val type: String,
    val updatedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(memory: UserMemory): UserMemoryView = UserMemoryView(
            name = memory.name,
            description = memory.description,
            content = memory.content,
            type = memory.type.name,
            updatedAt = memory.updatedAt,
        )
    }
}
