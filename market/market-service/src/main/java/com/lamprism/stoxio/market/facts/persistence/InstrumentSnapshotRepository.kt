package com.lamprism.stoxio.market.facts.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import java.time.Instant
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to normalized instrument fact observations.
 *
 * @author RollW
 */
@Component
class InstrumentSnapshotRepository(
    instrumentSnapshotDao: InstrumentSnapshotDao,
) : CommonRepository<InstrumentSnapshotEntity, Long>(instrumentSnapshotDao) {

    fun findLatest(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
    ): InstrumentSnapshotEntity? = findRecent(instrumentId, type, 1).firstOrNull()

    fun findRecent(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        limit: Int,
    ): List<InstrumentSnapshotEntity> {
        if (limit <= 0) {
            return emptyList()
        }
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(InstrumentSnapshotEntity_.instrumentId), instrumentId.canonical),
                    cb.equal(root.get(InstrumentSnapshotEntity_.dataType), type),
                )
            },
            PageRequest.of(
                0,
                limit,
                Sort.by(Sort.Direction.DESC, InstrumentSnapshotEntity_.OBSERVED_AT),
            ),
        ).content
    }

    fun findExact(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        observedAt: Instant,
    ): InstrumentSnapshotEntity? = findAll(
        { root, _, cb ->
            cb.and(
                cb.equal(root.get(InstrumentSnapshotEntity_.instrumentId), instrumentId.canonical),
                cb.equal(root.get(InstrumentSnapshotEntity_.dataType), type),
                cb.equal(root.get(InstrumentSnapshotEntity_.observedAt), observedAt),
            )
        },
    ).firstOrNull()
}
