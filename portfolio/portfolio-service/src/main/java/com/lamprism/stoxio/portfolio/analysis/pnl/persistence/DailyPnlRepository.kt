package com.lamprism.stoxio.portfolio.analysis.pnl.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Access to the portfolio_daily_pnl table. Keyed by an auto-increment id with a unique natural key
 * (user, instrument, date); queries go through Specifications and the generated metamodel rather
 * than JPQL, matching the rest of the codebase.
 *
 * @author RollW
 */
@Repository
class DailyPnlRepository(
    dailyPnlDao: DailyPnlDao,
) : CommonRepository<DailyPnlEntity, Long>(dailyPnlDao) {

    /**
     * Returns the stored daily P/L rows for [userId] within [start]..[end] inclusive, oldest first.
     */
    fun findByUserAndDateRange(userId: Long, start: LocalDate, end: LocalDate): List<DailyPnlEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(DailyPnlEntity_.userId), userId),
                    cb.between(root.get(DailyPnlEntity_.date), start, end),
                )
            },
            Sort.by(Sort.Direction.ASC, DailyPnlEntity_.DATE),
        )

    fun latestDateByUserAndInstrument(userId: Long, instrumentId: InstrumentId): LocalDate? {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(DailyPnlEntity_.userId), userId),
                    cb.equal(root.get(DailyPnlEntity_.instrumentId), instrumentId.canonical),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, DailyPnlEntity_.DATE)),
        ).firstOrNull()?.date
    }

    /**
     * Deletes the stored rows for one instrument from [fromDate] onward, so the backfiller can
     * rebuild that instrument's series after a trade changes the held quantity timeline. Returns the
     * number of rows removed.
     */
    fun deleteByUserAndInstrumentFrom(userId: Long, instrumentId: InstrumentId, fromDate: LocalDate): Long =
        delete { root, _, cb ->
            cb.and(
                cb.equal(root.get(DailyPnlEntity_.userId), userId),
                cb.equal(root.get(DailyPnlEntity_.instrumentId), instrumentId.canonical),
                cb.greaterThanOrEqualTo(root.get(DailyPnlEntity_.date), fromDate),
            )
        }

    fun replaceFrom(
        userId: Long,
        instrumentId: InstrumentId,
        fromDate: LocalDate,
        rows: Iterable<DailyPnlEntity>,
    ) {
        deleteByUserAndInstrumentFrom(userId, instrumentId, fromDate)
        saveAll(rows)
    }
}
