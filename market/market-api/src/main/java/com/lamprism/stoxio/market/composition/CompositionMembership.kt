package com.lamprism.stoxio.market.composition

/**
 * Links a constituent instrument to an owner composition without loading the full snapshot.
 *
 * @author RollW
 */
data class CompositionMembership(
    val constituentId: String,
    val ownerId: String,
    val provider: String,
)
