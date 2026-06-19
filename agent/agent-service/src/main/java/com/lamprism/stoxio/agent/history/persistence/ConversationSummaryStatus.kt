package com.lamprism.stoxio.agent.history.persistence

/**
 * Lifecycle status of a conversation summary. [ACTIVE] is the one summary currently projected into
 * the model's window for its conversation; [STALE] summaries are superseded (by a newer compaction or
 * invalidated because the active path changed) and kept only for audit.
 *
 * @author RollW
 */
enum class ConversationSummaryStatus {
    ACTIVE,
    STALE,
}
