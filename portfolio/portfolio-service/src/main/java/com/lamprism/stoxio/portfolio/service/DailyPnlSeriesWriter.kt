package com.lamprism.stoxio.portfolio.service

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.persistence.DailyPnlEntity
import com.lamprism.stoxio.portfolio.persistence.DailyPnlRepository
import java.time.LocalDate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Persists a rebuilt daily P/L series atomically after the backfiller finishes upstream reads.
 *
 * @author RollW
 */
@Component
class DailyPnlSeriesWriter(
    private val dailyPnlRepository: DailyPnlRepository,
) {

    @Transactional
    fun replaceFrom(userId: Long, instrumentId: InstrumentId, fromDate: LocalDate, rows: List<DailyPnlEntity>) {
        dailyPnlRepository.deleteByUserAndInstrumentFrom(userId, instrumentId, fromDate)
        if (rows.isEmpty()) {
            return
        }
        dailyPnlRepository.saveAll(rows)
    }
}
