package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.market.instrument.InstrumentCatalogEvidence
import com.lamprism.stoxio.market.instrument.InstrumentCatalogDetails
import com.lamprism.stoxio.market.instrument.InstrumentCatalogStatus
import java.time.Instant

/**
 * Pure lifecycle policy for source observations and aggregate catalog status.
 *
 * @author RollW
 */
class InstrumentCatalogMetadataUpdater {

    fun observe(
        metadata: InstrumentCatalogMetadata,
        source: String,
        evidence: InstrumentCatalogEvidence,
        observedAt: Instant,
        details: InstrumentCatalogDetails = InstrumentCatalogDetails(),
    ): InstrumentCatalogMetadata {
        val state = when (evidence) {
            InstrumentCatalogEvidence.PRESENT -> InstrumentCatalogObservationState.PRESENT
            InstrumentCatalogEvidence.INACTIVE -> InstrumentCatalogObservationState.INACTIVE
        }
        return replaceObservation(
            metadata,
            InstrumentCatalogSourceObservation(source, state, observedAt, 0, details),
        )
    }

    fun markMissing(
        metadata: InstrumentCatalogMetadata,
        source: String,
        observedAt: Instant,
    ): InstrumentCatalogMetadata {
        val existing = metadata.observations.firstOrNull { observation -> observation.source == source }
            ?: return metadata
        if (existing.state == InstrumentCatalogObservationState.INACTIVE) {
            return metadata
        }
        return replaceObservation(
            metadata,
            existing.copy(
                state = InstrumentCatalogObservationState.MISSING,
                observedAt = observedAt,
                consecutiveMisses = existing.consecutiveMisses + 1,
            ),
        )
    }

    fun aggregateStatus(
        currentStatus: InstrumentCatalogStatus,
        metadata: InstrumentCatalogMetadata,
    ): InstrumentCatalogStatus {
        if (metadata.observations.any { observation -> observation.state == InstrumentCatalogObservationState.PRESENT }) {
            return InstrumentCatalogStatus.ACTIVE
        }
        if (metadata.observations.any { observation -> observation.state == InstrumentCatalogObservationState.INACTIVE }) {
            return InstrumentCatalogStatus.INACTIVE
        }
        val sufficientlyMissing = metadata.observations.isNotEmpty() && metadata.observations.all { observation ->
            observation.state == InstrumentCatalogObservationState.MISSING &&
                observation.consecutiveMisses >= MISSING_SYNCHRONIZATION_THRESHOLD
        }
        return if (sufficientlyMissing) InstrumentCatalogStatus.UNVERIFIED else currentStatus
    }

    private fun replaceObservation(
        metadata: InstrumentCatalogMetadata,
        replacement: InstrumentCatalogSourceObservation,
    ): InstrumentCatalogMetadata {
        val retained = metadata.observations.filterNot { observation -> observation.source == replacement.source }
        return metadata.copy(observations = (retained + replacement).sortedBy { observation -> observation.source })
    }

    companion object {
        private const val MISSING_SYNCHRONIZATION_THRESHOLD = 3
    }
}
