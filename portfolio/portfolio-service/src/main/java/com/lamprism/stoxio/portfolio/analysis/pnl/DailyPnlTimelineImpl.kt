package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.portfolio.analysis.pnl.persistence.DailyPnlEntity
import com.lamprism.stoxio.portfolio.analysis.pnl.persistence.DailyPnlRepository
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Repository-backed daily P/L timeline.
 *
 * @author RollW
 */
@Service
class DailyPnlTimelineImpl(
    private val dailyPnlRepository: DailyPnlRepository,
) : DailyPnlTimeline {
    override fun entries(userId: Long, start: LocalDate, end: LocalDate): List<DailyPnlEntry> {
        return dailyPnlRepository.findByUserAndDateRange(userId, start, end).map { it.toEntry() }
    }

    private fun DailyPnlEntity.toEntry(): DailyPnlEntry {
        return DailyPnlEntry(
            instrumentId = instrumentId,
            date = date,
            profitLoss = profitLoss,
            closeValue = closeValue,
            currency = currency,
        )
    }
}
