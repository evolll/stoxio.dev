package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.agent.history.ConversationWriter
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary

/**
 * Wires snapshot capture as the primary conversation writer.
 *
 * @author RollW
 */
@Configuration
class SnapshotConversationHistoryConfiguration {

    @Bean
    @Primary
    fun snapshotAwareConversationWriter(
        @Qualifier("conversationHistoryStore") conversationWriter: ConversationWriter,
        snapshotCapturer: DirectiveSnapshotCapturer,
    ): ConversationWriter = SnapshotAwareConversationWriter(conversationWriter, snapshotCapturer)
}
