package com.lamprism.stoxio.portfolio.event.ledger

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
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

    override fun byUserAndInstrumentAfter(
        userId: Long,
        instrumentId: InstrumentId,
        after: PortfolioEvent?,
        limit: Int,
    ): List<PortfolioEvent> {
        return portfolioEventRepository.findByUserAndInstrumentAfter(userId, instrumentId, after, limit)
            .map { it.toPortfolioEvent() }
    }

    override fun firstByUserAndInstrument(userId: Long, instrumentId: InstrumentId): PortfolioEvent? =
        portfolioEventRepository.findFirstByUserAndInstrument(userId, instrumentId)?.toPortfolioEvent()

    override fun firstByInstrument(instrumentId: InstrumentId): PortfolioEvent? =
        portfolioEventRepository.findFirstByInstrument(instrumentId)?.toPortfolioEvent()

    override fun instrumentIdsByUserAfter(
        userId: Long,
        afterInstrumentId: String?,
        limit: Int,
    ): List<InstrumentId> = portfolioEventRepository.findInstrumentIdsByUserAfter(
        userId,
        afterInstrumentId,
        limit,
    )

    override fun instrumentIdsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId> =
        portfolioEventRepository.findInstrumentIdsAfter(afterInstrumentId, limit)

    override fun userIdsAfter(afterUserId: Long?, limit: Int): List<Long> =
        portfolioEventRepository.findUserIdsAfter(afterUserId, limit)

    override fun userIdsBySourceImpactAfter(
        sourceInstrumentEventId: String,
        afterUserId: Long?,
        limit: Int,
    ): List<Long> = portfolioEventRepository.findUserIdsBySourceInstrumentEventAfter(
        sourceInstrumentEventId,
        afterUserId,
        limit,
    )

}
