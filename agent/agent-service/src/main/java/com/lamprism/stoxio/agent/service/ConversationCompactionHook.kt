package com.lamprism.stoxio.agent.service

import org.springframework.stereotype.Component

/**
 * Post-turn hook that compacts a conversation once it grows long. Delegates to [ConversationCompactor],
 * which decides whether the window is over the trigger and runs the (asynchronous) compaction; this
 * hook just fires it after every completed turn.
 *
 * @author RollW
 */
@Component
class ConversationCompactionHook(
    private val compactor: ConversationCompactor,
) : PostTurnHook {

    override fun onTurnComplete(context: PostTurnContext) {
        compactor.maybeCompactAsync(context.conversationId, context.modelResourceId)
    }
}
