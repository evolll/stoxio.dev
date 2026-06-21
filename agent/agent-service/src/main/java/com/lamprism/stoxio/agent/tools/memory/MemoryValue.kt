package com.lamprism.stoxio.agent.tools.memory

/**
 * A recalled memory entry. [value] is the full content, or null when the entry does not exist.
 *
 * @author RollW
 */
data class MemoryValue(
    val key: String,
    val value: String?,
    val type: String? = null,
)
