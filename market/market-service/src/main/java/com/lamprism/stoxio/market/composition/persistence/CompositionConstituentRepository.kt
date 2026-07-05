package com.lamprism.stoxio.market.composition.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.composition.CompositionConstituent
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
        findAll(
            { root, _, cb -> cb.equal(root.get(CompositionConstituentEntity_.snapshotResourceId), snapshotResourceId) },
            Sort.by(Sort.Direction.DESC, CompositionConstituentEntity_.WEIGHT_PERCENT),
        ).map { constituent -> constituent.toConstituent() }

    fun snapshotIdsContaining(instrumentId: InstrumentId): Set<String> =
        findAll(
            { root, _, cb -> cb.equal(root.get(CompositionConstituentEntity_.constituentInstrumentId), instrumentId) },
        ).map { constituent -> constituent.snapshotResourceId }.toSet()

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
