package com.lamprism.stoxio.agent.memory

/**
 * Category of a durable user memory entry. Drives nothing on the server; the model reads it to
 * understand what kind of fact it is recalling, and the index line helps decide whether a
 * `recallMemory` call is worth it.
 *
 * @author RollW
 */
enum class MemoryEntryType {
    /**
     * An explicit user preference or constraint the advisor should follow: risk tolerance, preferred
     * sectors, investment horizon. These guide every answer and should be loaded proactively (they
     * are part of the index, not deferred).
     */
    PREFERENCE,

    /**
     * A fact about the user the advisor may need later: "I own a second apartment", "I'm planning to
     * retire in 5 years". Not a directive, but worth recalling when relevant.
     */
    FACT,

    /**
     * A watchlist or watch-target the user has asked the advisor to keep an eye on. Distinct from the
     * portfolio watchlist (which is structured); this is free-form.
     */
    WATCHLIST,

    /**
     * The user's investing style, philosophy, or methodology: "I'm a value investor", "I never trade
     * on margin". These can change the framing of every analysis.
     */
    TRADE_STYLE,
}
