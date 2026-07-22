package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionSnapshot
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
        return snapshots.map { snapshot -> snapshot.toSnapshot(constituentRepository.constituentsOf(snapshot.resourceId)) }
    }

    fun findLatestComposition(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): CompositionSnapshot? =
        findCompositions(ownerType, ownerId, type).firstOrNull()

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
        return snapshots.map { snapshot -> snapshot.toSnapshot(constituentRepository.constituentsOf(snapshot.resourceId)) }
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
}
