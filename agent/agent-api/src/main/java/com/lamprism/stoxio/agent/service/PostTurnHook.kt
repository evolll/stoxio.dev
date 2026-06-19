package com.lamprism.stoxio.agent.service

/**
 * A side effect to run after a conversation turn completes (the assistant answer has been persisted).
 * Implementations are collected by Spring and invoked in turn by [AdvisoryService]; each decides for
 * itself whether the turn is relevant and whether to do its work asynchronously. Adding a new
 * post-turn behavior is therefore a matter of adding one bean, with no change to the advisory flow.
 *
 * Hooks must be the best effort: an implementation that throws or runs long must not affect the chat
 * response, so each should guard its own failures and offload slow work (for example to the shared
 * background executor).
 *
 * @author RollW
 */
interface PostTurnHook {

    fun onTurnComplete(context: PostTurnContext)
}
