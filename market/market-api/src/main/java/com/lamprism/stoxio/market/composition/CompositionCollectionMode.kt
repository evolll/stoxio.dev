package com.lamprism.stoxio.market.composition

/**
 * How a composition snapshot is collected or updated.
 *
 * @author RollW
 */
enum class CompositionCollectionMode {
    /** The collector replaces all constituents in this snapshot batch. */
    REPLACEMENT,

    /** The collector adds or updates one constituent in this snapshot batch. */
    INCREMENTAL,
}
