package com.lamprism.stoxio.portfolio.holding.availability

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import java.math.BigDecimal
import org.springframework.stereotype.Service

/**
 * Repository-backed sellable position guard.
 *
 * @author RollW
 */
@Service
class PositionAvailabilityImpl(
    private val holdingLotRepository: HoldingLotRepository,
) : PositionAvailability {
    override fun requireSellable(userId: Long, instrumentId: InstrumentId, quantity: BigDecimal) {
        val lots = holdingLotRepository.findByUserAndInstrumentForUpdate(userId, instrumentId)
        if (lots.isEmpty()) {
            throw StoxioException(PortfolioErrorCode.ERROR_HOLDING_NOT_FOUND)
        }
        val sellableQuantity = lots.fold(BigDecimal.ZERO) { total, lot -> total.add(lot.quantity) }
        if (sellableQuantity < quantity) {
            throw StoxioException(PortfolioErrorCode.ERROR_INSUFFICIENT_QUANTITY)
        }
    }
}
