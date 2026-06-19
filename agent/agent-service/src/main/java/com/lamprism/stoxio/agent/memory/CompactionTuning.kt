package com.lamprism.stoxio.agent.memory

/**
 * Tuning constants for token-based summary compaction. Compaction is driven by tokens (the last
 * turn's measured input token count, compared against the configured context window), not message
 * count. The message-count cap here is only a runaway backstop.
 *
 * @author RollW
 */
object CompactionTuning {

    /**
     * Runaway backstop for MessageWindowChatMemory.maxMessages: token compaction is the real gate, so
     * this only protects against an un-compacted window (compaction not yet run, or failing) being
     * sent whole to the model. Counted in langchain messages, of which the store produces several per
     * tool-using assistant row, so it is set well above any compacted "summary + tail" size.
     */
    const val MAX_WINDOW_MESSAGES = 400

    /** Last-turn input tokens above this fraction of the context window trigger async compaction. */
    const val SOFT_TRIGGER_RATIO = 0.75

    /** Above this fraction, the next turn compacts synchronously before sending (blocking). */
    const val HARD_TRIGGER_RATIO = 0.90

    /** Target fraction of the context window to keep verbatim as the recent tail after compaction. */
    const val KEEP_RECENT_RATIO = 0.25

    /** Minimum messages worth folding; below this, compaction is skipped. */
    const val MIN_COVERED = 4

    /** Tail turns kept verbatim when per-turn token deltas are unavailable (fallback anchor choice). */
    const val FALLBACK_KEEP_TURNS = 4
}
