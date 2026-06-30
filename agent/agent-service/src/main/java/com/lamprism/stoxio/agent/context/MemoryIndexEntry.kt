package com.lamprism.stoxio.agent.context

/**
 * A lightweight memory index row exposed to the model.
 *
 * @author RollW
 */
data class MemoryIndexEntry(
    val name: String,
    val description: String,
    val type: String,
)
