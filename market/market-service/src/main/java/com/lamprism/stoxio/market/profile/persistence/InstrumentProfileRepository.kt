package com.lamprism.stoxio.market.profile.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to instrument profile rows.
 *
 * @author RollW
 */
@Component
class InstrumentProfileRepository(
    instrumentProfileDao: InstrumentProfileDao,
) : CommonRepository<InstrumentProfileEntity, Long>(instrumentProfileDao) {

    fun findEffective(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
        date: LocalDate,
    ): InstrumentProfileEntity? {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(InstrumentProfileEntity_.instrumentId), instrumentId.canonical),
                    cb.equal(root.get(InstrumentProfileEntity_.profileType), type),
                    cb.lessThanOrEqualTo(root.get(InstrumentProfileEntity_.effectiveDate), date),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, InstrumentProfileEntity_.EFFECTIVE_DATE)),
        ).content.firstOrNull()
    }

    fun findLatest(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
    ): InstrumentProfileEntity? {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(InstrumentProfileEntity_.instrumentId), instrumentId.canonical),
                    cb.equal(root.get(InstrumentProfileEntity_.profileType), type),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, InstrumentProfileEntity_.EFFECTIVE_DATE)),
        ).content.firstOrNull()
    }

    fun findEffective(
        instrumentId: InstrumentId,
        date: LocalDate,
    ): List<InstrumentProfileEntity> {
        val rows = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(InstrumentProfileEntity_.instrumentId), instrumentId.canonical),
                    cb.lessThanOrEqualTo(root.get(InstrumentProfileEntity_.effectiveDate), date),
                )
            },
            Sort.by(
                Sort.Direction.ASC,
                InstrumentProfileEntity_.PROFILE_TYPE,
            ).and(
                Sort.by(Sort.Direction.DESC, InstrumentProfileEntity_.EFFECTIVE_DATE),
            ),
        )
        val effectiveRows = LinkedHashMap<InstrumentProfileType, InstrumentProfileEntity>()
        for (row in rows) {
            effectiveRows.putIfAbsent(row.profileType, row)
        }
        return effectiveRows.values.toList()
    }

    fun findLatest(instrumentId: InstrumentId): List<InstrumentProfileEntity> {
        val rows = findAll(
            { root, _, cb ->
                cb.equal(root.get(InstrumentProfileEntity_.instrumentId), instrumentId.canonical)
            },
            Sort.by(
                Sort.Direction.ASC,
                InstrumentProfileEntity_.PROFILE_TYPE,
            ).and(
                Sort.by(Sort.Direction.DESC, InstrumentProfileEntity_.EFFECTIVE_DATE),
            ),
        )
        val latestRows = LinkedHashMap<InstrumentProfileType, InstrumentProfileEntity>()
        for (row in rows) {
            latestRows.putIfAbsent(row.profileType, row)
        }
        return latestRows.values.toList()
    }

    fun findExact(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
        effectiveDate: LocalDate,
    ): InstrumentProfileEntity? {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(InstrumentProfileEntity_.instrumentId), instrumentId.canonical),
                    cb.equal(root.get(InstrumentProfileEntity_.profileType), type),
                    cb.equal(root.get(InstrumentProfileEntity_.effectiveDate), effectiveDate),
                )
            },
        ).firstOrNull()
    }
}
