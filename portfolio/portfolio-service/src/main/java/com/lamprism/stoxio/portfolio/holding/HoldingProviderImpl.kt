package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import org.springframework.stereotype.Service

/**
 * Holding provider backed by the holding table.
 *
 * @author RollW
 */
@Service
class HoldingProviderImpl(
    private val holdingRepository: HoldingRepository,
) : HoldingProvider {

    override fun listHoldings(userId: Long): List<Holding> {
        return holdingRepository.findByUser(userId).map { it.toHolding() }
    }
}
