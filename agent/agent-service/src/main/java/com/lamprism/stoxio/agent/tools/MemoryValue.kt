package com.lamprism.stoxio.agent.tools

/**
 * A recalled preference value, null when the key was never recorded.
 *
 * @author RollW
 */
data class MemoryValue(
    val key: String,
    val value: String?,
)
