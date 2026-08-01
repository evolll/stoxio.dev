package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingLotRepository
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import org.springframework.stereotype.Service

/**
 * Repository-backed cursor over users referenced by durable portfolio facts.
 *
 * @author RollW
 */
@Service
class ActivePortfolioUserCursorImpl(
    private val holdingLotRepository: HoldingLotRepository,
    private val portfolioEventLog: PortfolioEventLog,
    private val settledTradeQuery: SettledTradeQuery,
) : ActivePortfolioUserCursor {
    override fun after(afterUserId: Long?, limit: Int): List<Long> {
        return sequenceOf(
            holdingLotRepository.findActiveUserIdsAfter(afterUserId, limit),
            settledTradeQuery.userIdsAfter(afterUserId, limit),
            portfolioEventLog.userIdsAfter(afterUserId, limit),
        )
            .flatten()
            .distinct()
            .sorted()
            .take(limit)
            .toList()
    }
}
