package com.lamprism.stoxio.market.board

/**
 * The kind of board an instrument can belong to. Kept separate from InstrumentType because a board
 * is a classification group, not a tradable instrument, and folding it into InstrumentType would
 * force a non-tradable branch through every collector and routing decision.
 *
 * [GENERAL] is the unclassified default: the reachable per-stock membership source does not say
 * whether a board is an industry or a concept, so memberships are stored as GENERAL until a typed
 * board list (reachable from a deployed environment) can promote them to [INDUSTRY] or [CONCEPT].
 *
 * @author RollW
 */
enum class BoardType {
    GENERAL,
    INDUSTRY,
    CONCEPT,
}
