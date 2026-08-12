package com.lamprism.stoxio.market.composition

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.persistence.CompositionConstituentEntity
import com.lamprism.stoxio.market.composition.persistence.CompositionConstituentEntity_
import com.lamprism.stoxio.market.composition.persistence.CompositionConstituentRepository
import com.lamprism.stoxio.market.composition.persistence.CompositionRepository
import com.lamprism.stoxio.market.composition.persistence.CompositionSnapshotEntity
import jakarta.persistence.EntityManager
import java.math.BigDecimal
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.util.TreeMap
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

    override fun compositionHeadersForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): List<CompositionSnapshotHeader> =
        snapshotRepository.findCompositionHeadersForOwners(ownerType, ownerIds, type)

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

    override fun constituentIdsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
        asOfDate: LocalDate,
        providers: Collection<String>,
        pageRequest: PageRequest,
    ): Page<InstrumentId> {
        val snapshotIds = snapshotRepository.findSnapshotIdsForOwners(
            ownerType,
            ownerIds,
            type,
            asOfDate,
            providers,
        )
        return constituentRepository.findInstrumentIdsForSnapshots(snapshotIds, pageRequest)
    }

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
        val storedConstituents = canonicalConstituents(constituents)
        val contentHash = contentHashOf(storedConstituents)
        val existing = snapshotRepository.findExact(ownerType, ownerId, type, asOfDate, provider)
        if (existing != null && hasSameContent(existing, quality, coverage, metadata, storedConstituents, contentHash)) {
            return unchangedSnapshot(existing, ownerType, storedConstituents)
        }
        val snapshot = saveHeader(
            existing,
            ownerType,
            ownerId,
            type,
            asOfDate,
            provider,
            quality,
            coverage,
            metadata,
            storedConstituents.size,
            contentHash,
        )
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
        val storedConstituent = canonicalConstituent(constituent)
        if (storedConstituent == null) {
            val existing = snapshotRepository.findExact(ownerType, ownerId, type, asOfDate, provider)
            return existing?.let { snapshot ->
                snapshot.toSnapshot(constituentRepository.constituentsOf(snapshot.resourceId))
            } ?: saveHeader(
                null,
                ownerType,
                ownerId,
                type,
                asOfDate,
                provider,
                quality,
                coverage,
                metadata,
                0,
                EMPTY_CONTENT_HASH,
            ).toSnapshot(emptyList())
        }
        val existing = snapshotRepository.findExact(ownerType, ownerId, type, asOfDate, provider)
        val existingConstituents = existing?.let { snapshot ->
            constituentRepository.constituentsOf(snapshot.resourceId)
        }.orEmpty()
        val constituents = canonicalConstituents(existingConstituents
            .filterNot { item -> item.instrumentId == storedConstituent.instrumentId }
            .plus(storedConstituent))
        val contentHash = contentHashOf(constituents)
        if (existing != null && hasSameContent(existing, quality, coverage, metadata, constituents, contentHash)) {
            return unchangedSnapshot(existing, ownerType, constituents)
        }
        val snapshot = saveHeader(
            existing,
            ownerType,
            ownerId,
            type,
            asOfDate,
            provider,
            quality,
            coverage,
            metadata,
            constituents.size,
            contentHash,
        )
        if (existing == null || existingConstituents.none { item -> item.instrumentId == storedConstituent.instrumentId }) {
            saveConstituent(snapshot.resourceId, storedConstituent)
        } else {
            val stored = constituentRepository.findBySnapshotAndConstituent(
                snapshot.resourceId,
                InstrumentId.parse(storedConstituent.instrumentId),
            )
            if (stored != null) {
                stored.weightPercent = storedConstituent.weightPercent
                stored.metadata = storedConstituent.metadata
                constituentRepository.save(stored)
            }
        }
        return snapshot.toSnapshot(constituents)
    }

    private fun saveHeader(
        existing: CompositionSnapshotEntity?,
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
        asOfDate: LocalDate,
        provider: String,
        quality: CompositionQuality,
        coverage: BigDecimal?,
        metadata: CompositionMetadata,
        constituentCount: Int,
        contentHash: String,
    ): CompositionSnapshotEntity {
        val snapshot = existing ?: CompositionSnapshotEntity().also { it.resourceId = identifierGenerator.nextId() }
        snapshot.updatedAt = Instant.now()
        snapshot.ownerType = ownerType
        snapshot.ownerResourceId = ownerId
        snapshot.compositionType = type
        snapshot.asOfDate = asOfDate
        snapshot.provider = provider
        snapshot.quality = quality
        snapshot.coverage = coverage
        snapshot.metadata = metadata
        snapshot.constituentCount = constituentCount
        snapshot.contentHash = contentHash
        return snapshotRepository.save(snapshot)
    }

    private fun unchangedSnapshot(
        snapshot: CompositionSnapshotEntity,
        ownerType: CompositionOwnerType,
        constituents: List<CompositionConstituent>,
    ): CompositionSnapshot {
        if (ownerType == CompositionOwnerType.INSTRUMENT) {
            snapshot.updatedAt = Instant.now()
            snapshotRepository.save(snapshot)
        }
        return snapshot.toSnapshot(constituents)
    }

    private fun hasSameContent(
        snapshot: CompositionSnapshotEntity,
        quality: CompositionQuality,
        coverage: BigDecimal?,
        metadata: CompositionMetadata,
        constituents: List<CompositionConstituent>,
        contentHash: String,
    ): Boolean =
        snapshot.quality == quality &&
                sameCoverage(snapshot.coverage, coverage) &&
                sameMetadata(snapshot.metadata, metadata) &&
                snapshot.constituentCount == constituents.size &&
                snapshot.contentHash == contentHash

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
        val byInstrumentId = TreeMap<String, CompositionConstituent>()
        for (constituent in constituents) {
            val canonical = canonicalConstituent(constituent) ?: continue
            byInstrumentId[canonical.instrumentId] = canonical
        }
        return byInstrumentId.values.toList()
    }

    private fun canonicalConstituent(constituent: CompositionConstituent): CompositionConstituent? {
        val instrumentId = runCatching { InstrumentId.parse(constituent.instrumentId) }.getOrNull()
            ?: return null
        if (instrumentId.canonical == constituent.instrumentId) {
            return constituent
        }
        return constituent.copy(instrumentId = instrumentId.canonical)
    }

    private fun sameMetadata(left: CompositionMetadata, right: CompositionMetadata): Boolean =
        left.completeness == right.completeness &&
                left.collectionMode == right.collectionMode &&
                left.sourceProvider == right.sourceProvider &&
                left.taxonomyVersion == right.taxonomyVersion

    private fun sameCoverage(left: BigDecimal?, right: BigDecimal?): Boolean =
        left === right || left == null && right == null || left != null && right != null && left.compareTo(right) == 0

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

    private fun contentHashOf(constituents: List<CompositionConstituent>): String {
        val digest = MessageDigest.getInstance(HASH_ALGORITHM)
        for (constituent in constituents) {
            updateDigest(digest, constituent.instrumentId)
            updateDigest(digest, constituent.weightPercent?.stripTrailingZeros()?.toPlainString().orEmpty())
            updateDigest(digest, constituent.metadata.shares?.stripTrailingZeros()?.toPlainString().orEmpty())
            updateDigest(digest, constituent.metadata.marketValue?.stripTrailingZeros()?.toPlainString().orEmpty())
            updateDigest(digest, constituent.metadata.sourceProvider.orEmpty())
            updateDigest(digest, constituent.metadata.taxonomyVersion.orEmpty())
        }
        return digest.digest().joinToString(separator = "") { byte ->
            HEX_CHARS[(byte.toInt() ushr HIGH_NIBBLE_SHIFT) and NIBBLE_MASK].toString() +
                    HEX_CHARS[byte.toInt() and NIBBLE_MASK]
        }
    }

    private fun updateDigest(digest: MessageDigest, value: String) {
        digest.update(value.toByteArray(Charsets.UTF_8))
        digest.update(CONTENT_SEPARATOR)
    }

    companion object {
        private const val CONSTITUENT_BATCH_SIZE = 500
        private const val HASH_ALGORITHM = "SHA-256"
        private const val HIGH_NIBBLE_SHIFT = 4
        private const val NIBBLE_MASK = 0x0F
        private const val CONTENT_SEPARATOR: Byte = 0
        private const val EMPTY_CONTENT_HASH = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        private val HEX_CHARS = "0123456789abcdef".toCharArray()
    }
}
