package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.CompositionConstituent
import org.springframework.data.domain.PageRequest as JpaPageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Repository for stored composition constituents.
 *
 * @author RollW
 */
@Component
class CompositionConstituentRepository(
    constituentDao: CompositionConstituentDao,
) : CommonRepository<CompositionConstituentEntity, Long>(constituentDao) {

    fun constituentsOf(snapshotResourceId: String): List<CompositionConstituent> =
        constituentsOf(listOf(snapshotResourceId))[snapshotResourceId].orEmpty()

    /**
     * Loads constituents for several snapshots with one query, preserving weight order per snapshot.
     */
    fun constituentsOf(snapshotResourceIds: Collection<String>): Map<String, List<CompositionConstituent>> {
        val ids = snapshotResourceIds.distinct()
        if (ids.isEmpty()) {
            return emptyMap()
        }
        return findAll(
            { root, _, _ -> root.get(CompositionConstituentEntity_.snapshotResourceId).`in`(ids) },
            Sort.by(
                Sort.Order.asc(CompositionConstituentEntity_.SNAPSHOT_RESOURCE_ID),
                Sort.Order.desc(CompositionConstituentEntity_.WEIGHT_PERCENT),
            ),
        ).groupBy(
            keySelector = { entity -> entity.snapshotResourceId },
            valueTransform = { entity -> entity.toConstituent() },
        )
    }

    fun snapshotIdsContaining(instrumentId: InstrumentId): Set<String> =
        findAll(
            { root, _, cb -> cb.equal(root.get(CompositionConstituentEntity_.constituentInstrumentId), instrumentId) },
        ).map { constituent -> constituent.snapshotResourceId }.toSet()

    fun findByConstituentInstrumentIds(
        instrumentIds: Collection<InstrumentId>,
    ): List<CompositionConstituentEntity> {
        val ids = instrumentIds.distinct()
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll { root, _, cb ->
            root.get<InstrumentId>(CompositionConstituentEntity_.constituentInstrumentId).`in`(ids)
        }
    }

    fun findInstrumentIdsForSnapshots(
        snapshotResourceIds: Collection<String>,
        pageRequest: PageRequest,
    ): Page<InstrumentId> {
        val ids = snapshotResourceIds.distinct()
        if (ids.isEmpty()) {
            return Page(emptyList(), pageRequest.page, pageRequest.size, 0)
        }
        val result = findAll(
            { root, _, _ -> root.get<String>(CompositionConstituentEntity_.snapshotResourceId).`in`(ids) },
            JpaPageRequest.of(
                pageRequest.page,
                pageRequest.size,
                Sort.by(Sort.Direction.ASC, CompositionConstituentEntity_.CONSTITUENT_INSTRUMENT_ID),
            ),
        )
        return Page(
            content = result.content.map(CompositionConstituentEntity::constituentInstrumentId),
            page = pageRequest.page,
            size = pageRequest.size,
            total = result.totalElements,
        )
    }

    fun findBySnapshotAndConstituent(
        snapshotResourceId: String,
        instrumentId: InstrumentId,
    ): CompositionConstituentEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(CompositionConstituentEntity_.snapshotResourceId), snapshotResourceId),
                    cb.equal(root.get(CompositionConstituentEntity_.constituentInstrumentId), instrumentId),
                )
            },
        ).firstOrNull()
}
