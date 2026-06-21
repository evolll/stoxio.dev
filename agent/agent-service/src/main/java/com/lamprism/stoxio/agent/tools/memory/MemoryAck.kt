package com.lamprism.stoxio.agent.tools.memory

/**
 * Acknowledgement returned after saving or deleting a memory entry. [saved] is true when the write
 * succeeded; the model infers a failure from a false value.
 *
 * @author RollW
 */
data class MemoryAck(
    val saved: Boolean,
    val key: String,
)
