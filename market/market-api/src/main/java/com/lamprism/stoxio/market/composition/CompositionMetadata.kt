package com.lamprism.stoxio.market.composition

import java.time.Instant

/**
 * Structured low-frequency attributes attached to a composition snapshot.
 *
 * @author RollW
 */
data class CompositionMetadata(
    val completeness: CompositionCompleteness? = null,
    val collectionMode: CompositionCollectionMode? = null,
    val sourceProvider: String? = null,
    val observedAt: Instant? = null,
    val taxonomyVersion: String? = null,
)
