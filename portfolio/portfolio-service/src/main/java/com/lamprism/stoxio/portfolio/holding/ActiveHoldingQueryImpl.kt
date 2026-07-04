package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed active holding read model.
 *
 * @author RollW
 */
@Service
class ActiveHoldingQueryImpl(
    private val holdingRepository: HoldingRepository,
) : ActiveHoldingQuery {
    override fun byUser(userId: Long): List<Holding> {
        return holdingRepository.findByUser(userId).map { it.toHolding() }
    }

    override fun instrumentIds(): Set<InstrumentId> {
        return holdingRepository.findActiveInstrumentIds().toCollection(LinkedHashSet())
    }
}
