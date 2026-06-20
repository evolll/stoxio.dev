package com.lamprism.stoxio.agent.memory

import java.time.Instant

/**
 * A durable per-user memory entry stored by the advisor. Service-layer model; the web layer maps it
 * to its own view.
 *
 * @author RollW
 */
data class UserMemory(
    val userId: Long,
    val name: String,
    val description: String,
    val content: String,
    val type: MemoryEntryType,
    val createdAt: Instant,
    val updatedAt: Instant,
)
