package com.lamprism.stoxio.portfolio.holding.read

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.HoldingLot
import com.lamprism.stoxio.portfolio.holding.HoldingLotProvider
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import org.springframework.stereotype.Service

/**
 * Holding lot provider backed by the lot table.
 *
 * @author RollW
 */
@Service
class HoldingLotProviderImpl(
    private val holdingLotRepository: HoldingLotRepository,
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
) : HoldingLotProvider {
    override fun listLots(userId: Long): List<HoldingLot> {
        return holdingLotProjectionGate.readCurrentForUser(userId) {
            holdingLotRepository.findByUser(userId).map { it.toHoldingLot() }
        }
    }

    override fun listLots(userId: Long, instrumentId: InstrumentId): List<HoldingLot> {
        return holdingLotProjectionGate.readCurrent(userId, instrumentId) {
            holdingLotRepository.findActiveByUserAndInstrument(userId, instrumentId).map { it.toHoldingLot() }
        }
    }
}
