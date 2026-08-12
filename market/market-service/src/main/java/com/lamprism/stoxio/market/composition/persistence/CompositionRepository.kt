package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionMembership
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionSnapshot
import com.lamprism.stoxio.market.composition.CompositionSnapshotHeader
import com.lamprism.stoxio.market.composition.CompositionType
import java.time.Instant
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Repository facade for composition snapshots and their constituent items.
 *
 * @author RollW
 */
@Component
class CompositionRepository(
    private val snapshotDao: CompositionSnapshotDao,
    private val constituentRepository: CompositionConstituentRepository,
) : CommonRepository<CompositionSnapshotEntity, Long>(snapshotDao) {

    fun hasCompositions(
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): Boolean = count { root, _, cb ->
        cb.and(
            cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
            cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
        )
    } > 0

    fun hasCompositionsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): Boolean {
        val ids = ownerIds.distinct()
        if (ids.isEmpty()) {
            return false
        }
        return count { root, _, cb ->
            cb.and(
                cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                root.get<String>(CompositionSnapshotEntity_.ownerResourceId).`in`(ids),
                cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
            )
        } > 0
    }

    fun findLatestCompositionDate(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): LocalDate? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerResourceId), ownerId),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, CompositionSnapshotEntity_.AS_OF_DATE)),
        ).content.firstOrNull()?.asOfDate

    fun findLatestCompositionUpdatedAt(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): Instant? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerResourceId), ownerId),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, CompositionSnapshotEntity_.UPDATED_AT)),
        ).content.firstOrNull()?.updatedAt

    fun findLatestCompositionUpdatedAtForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): Map<String, Instant> {
        val ids = ownerIds.distinct()
        if (ids.isEmpty()) {
            return emptyMap()
        }
        return findAll { root, _, cb ->
            cb.and(
                cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                root.get<String>(CompositionSnapshotEntity_.ownerResourceId).`in`(ids),
                cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
            )
        }.groupBy { snapshot -> snapshot.ownerResourceId }
            .mapValues { (_, snapshots) -> snapshots.maxOf(CompositionSnapshotEntity::updatedAt) }
    }

    fun findCompositions(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): List<CompositionSnapshot> {
        val snapshots = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerResourceId), ownerId),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
            Sort.by(Sort.Direction.DESC, CompositionSnapshotEntity_.AS_OF_DATE),
        )
        return toSnapshots(snapshots)
    }

    fun findCompositionsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): List<CompositionSnapshot> {
        val ids = ownerIds.distinct()
        if (ids.isEmpty()) {
            return emptyList()
        }
        val snapshots = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    root.get<String>(CompositionSnapshotEntity_.ownerResourceId).`in`(ids),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
            Sort.by(
                Sort.Order.asc(CompositionSnapshotEntity_.OWNER_RESOURCE_ID),
                Sort.Order.desc(CompositionSnapshotEntity_.AS_OF_DATE),
            ),
        )
        return toSnapshots(snapshots)
    }

    fun findCompositionHeadersForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): List<CompositionSnapshotHeader> {
        val snapshots = findSnapshotHeaders(ownerType, ownerIds, type)
        return snapshots.map(CompositionSnapshotEntity::toHeader)
    }

    fun findSnapshotIdsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
        asOfDate: LocalDate,
        providers: Collection<String>,
    ): List<String> {
        val ids = ownerIds.distinct()
        val providerValues = providers.distinct()
        if (ids.isEmpty() || providerValues.isEmpty()) {
            return emptyList()
        }
        return findAll { root, _, cb ->
            cb.and(
                cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                root.get<String>(CompositionSnapshotEntity_.ownerResourceId).`in`(ids),
                cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                cb.equal(root.get(CompositionSnapshotEntity_.asOfDate), asOfDate),
                root.get<String>(CompositionSnapshotEntity_.provider).`in`(providerValues),
            )
        }.map(CompositionSnapshotEntity::resourceId)
    }

    fun findLatestCompositionsByCompleteness(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): List<CompositionSnapshot> {
        val snapshots = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerResourceId), ownerId),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
            Sort.by(Sort.Order.desc(CompositionSnapshotEntity_.AS_OF_DATE)),
        )
        val latestByCompleteness = snapshots
            .filter { snapshot ->
                when (snapshot.metadata.completeness) {
                    CompositionCompleteness.PARTIAL,
                    CompositionCompleteness.FULL -> true

                    null -> false
                }
            }
            .distinctBy { snapshot -> snapshot.metadata.completeness }
        return toSnapshots(latestByCompleteness)
    }

    fun findLatestComposition(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): CompositionSnapshot? {
        val snapshot = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerResourceId), ownerId),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, CompositionSnapshotEntity_.AS_OF_DATE)),
        ).content.firstOrNull() ?: return null
        val constituents = constituentRepository.constituentsOf(snapshot.resourceId)
        return snapshot.toSnapshot(constituents)
    }

    fun findCompositionsContaining(
        constituentId: InstrumentId,
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): List<CompositionSnapshot> {
        val snapshotIds = constituentRepository.snapshotIdsContaining(constituentId)
        if (snapshotIds.isEmpty()) {
            return emptyList()
        }
        val snapshots = findAll(
            { root, _, cb ->
                cb.and(
                    root.get(CompositionSnapshotEntity_.resourceId).`in`(snapshotIds),
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
        )
        return toSnapshots(snapshots)
    }

    fun findMembershipsContaining(
        constituentIds: Collection<InstrumentId>,
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): List<CompositionMembership> {
        val ids = constituentIds.distinct()
        if (ids.isEmpty()) {
            return emptyList()
        }
        val constituents = constituentRepository.findByConstituentInstrumentIds(ids)
        if (constituents.isEmpty()) {
            return emptyList()
        }
        val snapshotIds = constituents.mapTo(LinkedHashSet()) { constituent -> constituent.snapshotResourceId }
        val snapshots = findAll { root, _, cb ->
            cb.and(
                root.get<String>(CompositionSnapshotEntity_.resourceId).`in`(snapshotIds),
                cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
            )
        }
        if (snapshots.isEmpty()) {
            return emptyList()
        }
        val snapshotsById = snapshots.associateBy { snapshot -> snapshot.resourceId }
        return constituents.mapNotNull { constituent ->
            val snapshot = snapshotsById[constituent.snapshotResourceId] ?: return@mapNotNull null
            CompositionMembership(
                constituentId = constituent.constituentInstrumentId.canonical,
                ownerId = snapshot.ownerResourceId,
                provider = snapshot.provider,
            )
        }.distinct()
    }

    fun findExact(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
        asOfDate: LocalDate,
        provider: String,
    ): CompositionSnapshotEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerResourceId), ownerId),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                    cb.equal(root.get(CompositionSnapshotEntity_.asOfDate), asOfDate),
                    cb.equal(root.get(CompositionSnapshotEntity_.provider), provider),
                )
            },
        ).firstOrNull()

    private fun toSnapshots(snapshots: List<CompositionSnapshotEntity>): List<CompositionSnapshot> {
        val constituentsBySnapshot = constituentRepository.constituentsOf(
            snapshots.map { snapshot -> snapshot.resourceId },
        )
        return snapshots.map { snapshot ->
            snapshot.toSnapshot(constituentsBySnapshot[snapshot.resourceId].orEmpty())
        }
    }

    private fun findSnapshotHeaders(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): List<CompositionSnapshotEntity> {
        val ids = ownerIds.distinct()
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionSnapshotEntity_.ownerType), ownerType),
                    root.get<String>(CompositionSnapshotEntity_.ownerResourceId).`in`(ids),
                    cb.equal(root.get(CompositionSnapshotEntity_.compositionType), type),
                )
            },
            Sort.by(
                Sort.Order.asc(CompositionSnapshotEntity_.OWNER_RESOURCE_ID),
                Sort.Order.desc(CompositionSnapshotEntity_.AS_OF_DATE),
            ),
        )
    }
}
