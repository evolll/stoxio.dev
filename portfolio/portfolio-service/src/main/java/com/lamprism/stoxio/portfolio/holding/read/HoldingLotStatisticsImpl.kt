package com.lamprism.stoxio.portfolio.holding.read

import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed holding lot statistics.
 *
 * @author RollW
 */
@Service
class HoldingLotStatisticsImpl(
    private val holdingLotRepository: HoldingLotRepository,
) : HoldingLotStatistics {
    override fun positionCount(): Long {
        return holdingLotRepository.countActivePositions()
    }
}
