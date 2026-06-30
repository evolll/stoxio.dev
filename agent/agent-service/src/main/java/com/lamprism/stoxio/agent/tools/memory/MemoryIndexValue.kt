package com.lamprism.stoxio.agent.tools.memory

import com.lamprism.stoxio.agent.context.MemoryIndexEntry

/**
 * Latest memory index visible to the current conversation.
 *
 * @author RollW
 */
data class MemoryIndexValue(
    val entries: List<MemoryIndexEntry>,
)
