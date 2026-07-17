package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed cursor over users with active portfolio positions.
 *
 * @author RollW
 */
@Service
class ActivePortfolioUserCursorImpl(
    private val holdingLotRepository: HoldingLotRepository,
) : ActivePortfolioUserCursor {
    override fun after(afterUserId: Long?, limit: Int): List<Long> {
        return holdingLotRepository.findActiveUserIdsAfter(afterUserId, limit)
    }
}
