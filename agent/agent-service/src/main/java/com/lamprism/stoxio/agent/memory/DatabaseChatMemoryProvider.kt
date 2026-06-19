package com.lamprism.stoxio.agent.memory

import dev.langchain4j.memory.ChatMemory
import dev.langchain4j.memory.chat.ChatMemoryProvider
import dev.langchain4j.memory.chat.MessageWindowChatMemory
import org.springframework.stereotype.Component

/**
 * Supplies a chat memory per memory id, backed by the database store. Declaring this bean is enough
 * for the AI service to pick it up; the advisor interface is left untouched.
 *
 * @author RollW
 */
@Component
class DatabaseChatMemoryProvider(
    private val store: DatabaseChatMemoryStore,
) : ChatMemoryProvider {

    override fun get(memoryId: Any): ChatMemory =
        MessageWindowChatMemory.builder()
            .id(memoryId)
            // A runaway backstop only: token compaction (see ConversationCompactor) is the real gate
            // that keeps context bounded. This caps an un-compacted window so it is never sent whole.
            .maxMessages(CompactionTuning.MAX_WINDOW_MESSAGES)
            .chatMemoryStore(store)
            .build()
}
