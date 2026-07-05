package com.lamprism.stoxio.market.composition

/**
 * Structured low-frequency attributes attached to a composition snapshot.
 *
 * @author RollW
 */
data class CompositionMetadata(
    val completeness: CompositionCompleteness? = null,
    val collectionMode: CompositionCollectionMode? = null,
)
