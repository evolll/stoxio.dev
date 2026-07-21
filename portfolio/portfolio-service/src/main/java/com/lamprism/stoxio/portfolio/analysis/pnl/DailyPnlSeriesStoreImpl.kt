package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.analysis.pnl.persistence.DailyPnlEntity
import com.lamprism.stoxio.portfolio.analysis.pnl.persistence.DailyPnlRepository
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Repository-backed daily P/L series store.
 *
 * @author RollW
 */
@Service
class DailyPnlSeriesStoreImpl(
    private val dailyPnlRepository: DailyPnlRepository,
) : DailyPnlSeriesStore {
    @Transactional
    override fun replaceFrom(userId: Long, instrumentId: InstrumentId, fromDate: LocalDate, rows: List<DailyPnlDraft>) {
        dailyPnlRepository.replaceFrom(userId, instrumentId, fromDate, rows.map { it.toEntity() })
    }

    override fun latestDate(userId: Long, instrumentId: InstrumentId): LocalDate? {
        return dailyPnlRepository.latestDateByUserAndInstrument(userId, instrumentId)
    }

    private fun DailyPnlDraft.toEntity(): DailyPnlEntity {
        val entity = DailyPnlEntity()
        entity.userId = userId
        entity.instrumentId = instrumentId.canonical
        entity.date = date
        entity.profitLoss = profitLoss
        entity.closeValue = closeValue
        entity.currency = currency
        return entity
    }
}
