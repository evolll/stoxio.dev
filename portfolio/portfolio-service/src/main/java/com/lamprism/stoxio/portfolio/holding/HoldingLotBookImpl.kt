package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed lot book.
 *
 * @author RollW
 */
@Service
class HoldingLotBookImpl(
    private val holdingLotRepository: HoldingLotRepository,
) : HoldingLotBook {
    override fun activeLots(userId: Long): List<HoldingLot> {
        return holdingLotRepository.findByUser(userId).map { it.toHoldingLot() }
    }

    override fun activeLots(userId: Long, instrumentId: InstrumentId): List<HoldingLot> {
        return holdingLotRepository.findActiveByUserAndInstrument(userId, instrumentId).map { it.toHoldingLot() }
    }
}
