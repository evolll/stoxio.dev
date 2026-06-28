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
    override fun activeSnapshots(userId: Long): List<HoldingSnapshot> {
        return holdingRepository.findByUser(userId).map { it.toSnapshot() }
    }

    override fun activeSnapshots(userId: Long, instrumentId: InstrumentId): List<HoldingSnapshot> {
        return holdingRepository.findActiveByUserAndInstrument(userId, instrumentId)?.let { listOf(it.toSnapshot()) }
            ?: emptyList()
    }

    private fun HoldingEntity.toSnapshot(): HoldingSnapshot {
        return HoldingSnapshot(
            instrumentId = instrumentId,
            quantity = quantity,
            costPrice = costPrice,
            currency = currency,
        )
    }
}
