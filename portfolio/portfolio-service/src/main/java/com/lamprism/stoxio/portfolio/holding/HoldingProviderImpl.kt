package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Holding provider backed by the holding table.
 *
 * @author RollW
 */
@Service
class HoldingProviderImpl(
    private val holdingRepository: HoldingRepository,
) : HoldingProvider {

    @Transactional
    override fun remove(userId: Long, instrumentId: InstrumentId) {
        val holding = holdingRepository.findActiveByUserAndInstrument(userId, instrumentId)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        holdingRepository.delete(holding)
    }

    override fun listHoldings(userId: Long): List<Holding> {
        return holdingRepository.findByUser(userId).map { it.toHolding() }
    }
}
