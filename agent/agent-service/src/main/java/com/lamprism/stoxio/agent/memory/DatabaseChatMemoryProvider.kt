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
            // A fixed 20 message window bounds the tokens sent to the model per call; older turns
            // remain in full history but are dropped from the live context.
            .maxMessages(WINDOW_SIZE)
            .chatMemoryStore(store)
            .build()

    companion object {
        private const val WINDOW_SIZE = 20
    }
}
