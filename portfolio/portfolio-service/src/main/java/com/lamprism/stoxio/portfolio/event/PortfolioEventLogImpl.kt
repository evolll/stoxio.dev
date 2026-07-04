package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Repository-backed portfolio event read model.
 *
 * @author RollW
 */
@Service
class PortfolioEventLogImpl(
    private val portfolioEventRepository: PortfolioEventRepository,
) : PortfolioEventLog {
    override fun byUser(userId: Long, instrumentId: InstrumentId?): List<PortfolioEvent> {
        return portfolioEventRepository.findByUser(userId, instrumentId).map { it.toPortfolioEvent() }
    }

    override fun byUserAndInstrumentOnOrBefore(
        userId: Long,
        instrumentId: InstrumentId,
        date: LocalDate,
    ): List<PortfolioEvent> {
        return portfolioEventRepository.findByUserAndInstrumentOnOrBefore(userId, instrumentId, date)
            .map { it.toPortfolioEvent() }
    }

    override fun hasSourceImpact(sourceInstrumentEventId: String, userId: Long): Boolean {
        return portfolioEventRepository.existsBySourceInstrumentEventAndUser(sourceInstrumentEventId, userId)
    }

    override fun bySourceImpact(sourceInstrumentEventId: String, userId: Long): List<PortfolioEvent> {
        val event = portfolioEventRepository.findBySourceInstrumentEventAndUser(sourceInstrumentEventId, userId)
            ?: return emptyList()
        return listOf(event.toPortfolioEvent())
    }
}
