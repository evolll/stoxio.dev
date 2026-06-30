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
