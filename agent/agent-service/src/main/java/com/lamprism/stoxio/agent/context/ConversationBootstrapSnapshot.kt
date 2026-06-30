package com.lamprism.stoxio.agent.context

/**
 * Per-conversation context snapshot captured once when a conversation is created.
 *
 * @author RollW
 */
data class ConversationBootstrapSnapshot(
    val version: Int,
    val username: String,
    val profile: UserProfileSnapshot,
    val memoryIndex: List<MemoryIndexEntry>,
    val createdAt: String,
    val instruction: String,
)
