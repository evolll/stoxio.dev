package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.agent.history.ConversationHistory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary

/**
 * Wires snapshot capture as the primary conversation history facade.
 *
 * @author RollW
 */
@Configuration
class SnapshotConversationHistoryConfiguration {

    @Bean
    @Primary
    fun snapshotAwareConversationHistory(
        @Qualifier("conversationHistoryImpl") conversationHistory: ConversationHistory,
        snapshotCapturer: DirectiveSnapshotCapturer,
    ): ConversationHistory = SnapshotAwareConversationHistory(conversationHistory, snapshotCapturer)
}
