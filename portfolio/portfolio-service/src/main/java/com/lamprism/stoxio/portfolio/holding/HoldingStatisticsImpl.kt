package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed holding statistics.
 *
 * @author RollW
 */
@Service
class HoldingStatisticsImpl(
    private val holdingRepository: HoldingRepository,
) : HoldingStatistics {
    override fun holdingCount(): Long {
        return holdingRepository.countAll()
    }
}
