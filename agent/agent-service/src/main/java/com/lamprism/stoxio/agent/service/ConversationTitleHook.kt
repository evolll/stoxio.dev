package com.lamprism.stoxio.agent.service

import java.util.concurrent.Executor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Component

/**
 * Post-turn hook that, for a conversation's first turn, generates a title from the exchange. Runs on
 * the shared background executor so it never delays the chat response; failure is logged and leaves
 * the placeholder title in place. Only the first turn is handled, so a manual rename is never
 * overwritten.
 *
 * @author RollW
 */
@Component
class ConversationTitleHook(
    private val titleGenerator: ConversationTitleGenerator,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) : PostTurnHook {

    override fun onTurnComplete(context: PostTurnContext) {
        if (!context.isNewConversation) {
            return
        }
        executor.execute {
            runCatching {
                titleGenerator.generateAndStore(
                    context.conversationId,
                    context.question,
                    context.answerText,
                    context.modelResourceId,
                )
            }.onFailure {
                logger.warn("Title generation failed for {}: {}", context.conversationId, it.message)
            }
        }
    }

    companion object {
        private val logger = LoggerFactory.getLogger(ConversationTitleHook::class.java)
    }
}
