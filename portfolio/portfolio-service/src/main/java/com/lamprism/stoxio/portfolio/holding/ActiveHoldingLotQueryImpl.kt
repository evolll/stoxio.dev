package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed active holding lot read model.
 *
 * @author RollW
 */
@Service
class ActiveHoldingLotQueryImpl(
    private val holdingLotRepository: HoldingLotRepository,
) : ActiveHoldingLotQuery {
    override fun byUser(userId: Long): List<HoldingLot> {
        return holdingLotRepository.findByUser(userId).map { it.toHoldingLot() }
    }

    override fun instrumentIds(): Set<InstrumentId> {
        return holdingLotRepository.findActiveInstrumentIds().toCollection(LinkedHashSet())
    }
}
