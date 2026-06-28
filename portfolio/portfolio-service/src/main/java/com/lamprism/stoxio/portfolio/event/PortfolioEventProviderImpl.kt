package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed portfolio event read provider.
 *
 * @author RollW
 */
@Service
class PortfolioEventProviderImpl(
    private val portfolioEventRepository: PortfolioEventRepository,
) : PortfolioEventProvider {
    override fun list(userId: Long, instrumentId: InstrumentId?): List<PortfolioEvent> {
        return portfolioEventRepository.findByUser(userId, instrumentId)
            .map {
                it.toPortfolioEvent()
            }
    }
}
