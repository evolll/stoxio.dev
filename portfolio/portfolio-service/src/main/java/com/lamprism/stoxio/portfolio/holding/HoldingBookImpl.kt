package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingEntity
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed holding book.
 *
 * @author RollW
 */
@Service
class HoldingBookImpl(
    private val holdingRepository: HoldingRepository,
) : HoldingBook {
    override fun activeLots(userId: Long): List<HoldingLot> {
        return holdingRepository.findByUser(userId).map { it.toLot() }
    }

    override fun activeLots(userId: Long, instrumentId: InstrumentId): List<HoldingLot> {
        return holdingRepository.findActiveLotsByUserAndInstrument(userId, instrumentId).map { it.toLot() }
    }

    private fun HoldingEntity.toLot(): HoldingLot {
        return HoldingLot(
            instrumentId = instrumentId,
            quantity = quantity,
            costPrice = costPrice,
            currency = currency,
        )
    }
}
