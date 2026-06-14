package com.lamprism.stoxio.portfolio.persistence

import java.time.LocalDate
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor

/**
 * Access to the portfolio_daily_pnl table. Uses a composite (user, instrument, date) key, so it is a
 * plain JpaRepository, but queries go through Specifications and the generated metamodel rather than
 * JPQL, matching the rest of the codebase.
 *
 * @author RollW
 */
interface DailyPnlRepository : JpaRepository<DailyPnlEntity, DailyPnlId>, JpaSpecificationExecutor<DailyPnlEntity> {

    /**
     * Returns the stored daily P/L rows for [userId] within [start]..[end] inclusive, oldest first.
     */
    fun findByUserAndDateRange(userId: Long, start: LocalDate, end: LocalDate): List<DailyPnlEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<Long>(DailyPnlEntity_.USER_ID), userId),
                    cb.between(root.get(DailyPnlEntity_.DATE), start, end),
                )
            },
            Sort.by(Sort.Direction.ASC, DailyPnlEntity_.DATE),
        )

    /**
     * Deletes the stored rows for one instrument from [fromDate] onward, so the backfiller can
     * rebuild that instrument's series after a trade changes the held quantity timeline. Returns the
     * number of rows removed.
     */
    fun deleteByUserAndInstrumentFrom(userId: Long, instrumentId: String, fromDate: LocalDate): Long =
        delete { root, _, cb ->
            cb.and(
                cb.equal(root.get<Long>(DailyPnlEntity_.USER_ID), userId),
                cb.equal(root.get<String>(DailyPnlEntity_.INSTRUMENT_ID), instrumentId),
                cb.greaterThanOrEqualTo(root.get(DailyPnlEntity_.DATE), fromDate),
            )
        }
}
