package com.lamprism.stoxio.portfolio.holding.read

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.HoldingLot
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import org.springframework.stereotype.Service

/**
 * Repository-backed lot book.
 *
 * @author RollW
 */
@Service
class HoldingLotBookImpl(
    private val holdingLotRepository: HoldingLotRepository,
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
) : HoldingLotBook {
    override fun activeLots(userId: Long): List<HoldingLot> {
        return holdingLotProjectionGate.readCurrentForUser(userId) {
            holdingLotRepository.findByUser(userId).map { it.toHoldingLot() }
        }
    }

    override fun activeLots(userId: Long, instrumentId: InstrumentId): List<HoldingLot> {
        return holdingLotProjectionGate.readCurrent(userId, instrumentId) {
            holdingLotRepository.findActiveByUserAndInstrument(userId, instrumentId).map { it.toHoldingLot() }
        }
    }
}
