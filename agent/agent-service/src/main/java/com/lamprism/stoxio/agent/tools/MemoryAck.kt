package com.lamprism.stoxio.agent.tools

/**
 * Acknowledgement returned after recording a user preference.
 *
 * @author RollW
 */
data class MemoryAck(
    val saved: Boolean,
    val key: String,
)
