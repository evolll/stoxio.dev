package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import java.math.BigDecimal
import org.springframework.stereotype.Service

/**
 * Repository-backed holding availability guard.
 *
 * @author RollW
 */
@Service
class HoldingAvailabilityImpl(
    private val holdingRepository: HoldingRepository,
) : HoldingAvailability {
    override fun requireSellable(userId: Long, instrumentId: InstrumentId, quantity: BigDecimal) {
        val holding = holdingRepository.findByUserAndInstrumentForUpdate(userId, instrumentId)
            ?: throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        if (holding.quantity < quantity) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSUFFICIENT_QUANTITY)
        }
    }
}
