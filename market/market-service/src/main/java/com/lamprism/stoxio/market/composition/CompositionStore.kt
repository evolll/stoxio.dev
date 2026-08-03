package com.lamprism.stoxio.market.composition

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.persistence.CompositionConstituentEntity
import com.lamprism.stoxio.market.composition.persistence.CompositionConstituentEntity_
import com.lamprism.stoxio.market.composition.persistence.CompositionConstituentRepository
import com.lamprism.stoxio.market.composition.persistence.CompositionRepository
import com.lamprism.stoxio.market.composition.persistence.CompositionSnapshotEntity
import jakarta.persistence.EntityManager
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Application-facing store for generic composition snapshots.
 *
 * @author RollW
 */
@Component
class CompositionStore(
    private val snapshotRepository: CompositionRepository,
    private val constituentRepository: CompositionConstituentRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val entityManager: EntityManager,
) : CompositionArchive, CompositionRecorder {

    override fun hasCompositions(
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): Boolean = snapshotRepository.hasCompositions(ownerType, type)

    override fun hasCompositionsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): Boolean = snapshotRepository.hasCompositionsForOwners(ownerType, ownerIds, type)

    override fun latestCompositionDate(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): LocalDate? = snapshotRepository.findLatestCompositionDate(ownerType, ownerId, type)

    override fun latestCompositionUpdatedAt(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): Instant? = snapshotRepository.findLatestCompositionUpdatedAt(ownerType, ownerId, type)

    override fun latestCompositionUpdatedAtForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): Map<String, Instant> = snapshotRepository.findLatestCompositionUpdatedAtForOwners(ownerType, ownerIds, type)

    override fun compositions(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): List<CompositionSnapshot> = snapshotRepository.findCompositions(ownerType, ownerId, type)

    override fun compositionsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): List<CompositionSnapshot> = snapshotRepository.findCompositionsForOwners(ownerType, ownerIds, type)

    override fun latestCompositionsByCompleteness(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): List<CompositionSnapshot> =
        snapshotRepository.findLatestCompositionsByCompleteness(ownerType, ownerId, type)

    override fun latestComposition(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): CompositionSnapshot? = snapshotRepository.findLatestComposition(ownerType, ownerId, type)

    override fun compositionsContaining(
        constituentId: InstrumentId,
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): List<CompositionSnapshot> = snapshotRepository.findCompositionsContaining(constituentId, ownerType, type)

    override fun membershipsContaining(
        constituentIds: Collection<InstrumentId>,
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): List<CompositionMembership> =
        snapshotRepository.findMembershipsContaining(constituentIds, ownerType, type)

    @Transactional
    override fun replaceConstituents(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
        asOfDate: LocalDate,
        provider: String,
        quality: CompositionQuality,
        coverage: BigDecimal?,
        metadata: CompositionMetadata,
        constituents: List<CompositionConstituent>,
    ): CompositionSnapshot {
        val snapshot = saveHeader(ownerType, ownerId, type, asOfDate, provider, quality, coverage, metadata)
        val storedConstituents = canonicalConstituents(constituents)
        replaceStoredConstituents(snapshot.resourceId, storedConstituents)
        return snapshot.toSnapshot(storedConstituents)
    }

    @Transactional
    override fun recordConstituent(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
        asOfDate: LocalDate,
        provider: String,
        quality: CompositionQuality,
        coverage: BigDecimal?,
        metadata: CompositionMetadata,
        constituent: CompositionConstituent,
    ): CompositionSnapshot {
        val snapshot = saveHeader(ownerType, ownerId, type, asOfDate, provider, quality, coverage, metadata)
        val storedConstituent = canonicalConstituent(constituent)
        if (storedConstituent != null) {
            saveConstituent(snapshot.resourceId, storedConstituent)
        }
        return snapshot.toSnapshot(constituentRepository.constituentsOf(snapshot.resourceId))
    }

    private fun saveHeader(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
        asOfDate: LocalDate,
        provider: String,
        quality: CompositionQuality,
        coverage: BigDecimal?,
        metadata: CompositionMetadata,
    ): CompositionSnapshotEntity {
        val snapshot = snapshotRepository.findExact(ownerType, ownerId, type, asOfDate, provider)
            ?: CompositionSnapshotEntity().also { it.resourceId = identifierGenerator.nextId() }
        snapshot.updatedAt = Instant.now()
        snapshot.ownerType = ownerType
        snapshot.ownerResourceId = ownerId
        snapshot.compositionType = type
        snapshot.asOfDate = asOfDate
        snapshot.provider = provider
        snapshot.quality = quality
        snapshot.coverage = coverage
        snapshot.metadata = metadata
        return snapshotRepository.save(snapshot)
    }

    private fun replaceStoredConstituents(
        snapshotResourceId: String,
        constituents: List<CompositionConstituent>,
    ) {
        constituentRepository.delete { root, _, cb ->
            cb.equal(root.get(CompositionConstituentEntity_.snapshotResourceId), snapshotResourceId)
        }
        constituentRepository.flush()
        entityManager.clear()
        for (chunk in constituents.chunked(CONSTITUENT_BATCH_SIZE)) {
            constituentRepository.saveAllAndFlush(
                chunk.map { constituent -> entityOf(snapshotResourceId, constituent) },
            )
            entityManager.clear()
        }
    }

    private fun saveConstituent(snapshotResourceId: String, constituent: CompositionConstituent) {
        val instrumentId = InstrumentId.parse(constituent.instrumentId)
        val entity = constituentRepository.findBySnapshotAndConstituent(snapshotResourceId, instrumentId)
            ?: CompositionConstituentEntity()
        entity.snapshotResourceId = snapshotResourceId
        entity.constituentInstrumentId = instrumentId
        entity.weightPercent = constituent.weightPercent
        entity.metadata = constituent.metadata
        constituentRepository.save(entity)
    }

    private fun canonicalConstituents(constituents: List<CompositionConstituent>): List<CompositionConstituent> {
        return constituents.mapNotNull(::canonicalConstituent)
    }

    private fun canonicalConstituent(constituent: CompositionConstituent): CompositionConstituent? {
        val instrumentId = runCatching { InstrumentId.parse(constituent.instrumentId) }.getOrNull()
            ?: return null
        if (instrumentId.canonical == constituent.instrumentId) {
            return constituent
        }
        return constituent.copy(instrumentId = instrumentId.canonical)
    }

    private fun entityOf(
        snapshotResourceId: String,
        constituent: CompositionConstituent,
    ): CompositionConstituentEntity {
        val instrumentId = InstrumentId.parse(constituent.instrumentId)
        return CompositionConstituentEntity().also { entity ->
            entity.snapshotResourceId = snapshotResourceId
            entity.constituentInstrumentId = instrumentId
            entity.weightPercent = constituent.weightPercent
            entity.metadata = constituent.metadata
        }
    }

    companion object {
        private const val CONSTITUENT_BATCH_SIZE = 500
    }
}
