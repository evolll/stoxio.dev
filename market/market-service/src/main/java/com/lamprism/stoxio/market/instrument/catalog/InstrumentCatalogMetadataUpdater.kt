package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.instrument.InstrumentCatalogDetails
import com.lamprism.stoxio.market.instrument.InstrumentCatalogEvidence
import com.lamprism.stoxio.market.instrument.InstrumentCatalogStatus
import java.time.Instant
import java.time.LocalDate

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

    fun recordObservationRange(
        metadata: InstrumentCatalogMetadata,
        adjustmentBasis: CandleAdjustmentBasis,
        verifiedFromDate: LocalDate,
        verifiedThroughDate: LocalDate,
        observedDates: List<LocalDate>,
        inactive: Boolean,
        source: String,
    ): InstrumentCatalogMetadata {
        require(!verifiedFromDate.isAfter(verifiedThroughDate)) {
            "Verified observation range is invalid."
        }
        val existing = metadata.observationBoundaries.firstOrNull { boundary ->
            boundary.adjustmentBasis == adjustmentBasis
        }
        val firstObserved = observedDates.minOrNull()
        val latestObserved = observedDates.maxOrNull()
        val firstObservationDate = earlier(existing?.firstObservationDate, firstObserved)
        val latestObservationDate = later(existing?.latestObservationDate, latestObserved)
        val replacement = InstrumentObservationBoundary(
            adjustmentBasis = adjustmentBasis,
            verifiedFromDate = earlier(existing?.verifiedFromDate, verifiedFromDate) ?: verifiedFromDate,
            verifiedThroughDate = later(existing?.verifiedThroughDate, verifiedThroughDate) ?: verifiedThroughDate,
            firstObservationDate = firstObservationDate,
            latestObservationDate = latestObservationDate,
            terminationDate = if (inactive) latestObservationDate else null,
            source = source,
        )
        val retained = metadata.observationBoundaries.filterNot { boundary ->
            boundary.adjustmentBasis == adjustmentBasis
        }
        return metadata.copy(
            observationBoundaries = (retained + replacement).sortedBy { boundary -> boundary.adjustmentBasis.ordinal },
        )
    }

    private fun replaceObservation(
        metadata: InstrumentCatalogMetadata,
        replacement: InstrumentCatalogSourceObservation,
    ): InstrumentCatalogMetadata {
        val retained = metadata.observations.filterNot { observation -> observation.source == replacement.source }
        return metadata.copy(observations = (retained + replacement).sortedBy { observation -> observation.source })
    }

    private fun earlier(first: LocalDate?, second: LocalDate?): LocalDate? {
        if (first == null) {
            return second
        }
        if (second == null) {
            return first
        }
        return minOf(first, second)
    }

    private fun later(first: LocalDate?, second: LocalDate?): LocalDate? {
        if (first == null) {
            return second
        }
        if (second == null) {
            return first
        }
        return maxOf(first, second)
    }

    companion object {
        private const val MISSING_SYNCHRONIZATION_THRESHOLD = 3
    }
}
