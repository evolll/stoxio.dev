package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.ActiveHoldingLotQuery
import com.lamprism.stoxio.portfolio.trade.SettledTradeQuery
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Portfolio-backed synchronization scope for instrument events.
 *
 * @author RollW
 */
@Service
class InstrumentEventPortfolioScopeImpl(
    private val settledTradeQuery: SettledTradeQuery,
    private val activeHoldingLotQuery: ActiveHoldingLotQuery,
    private val portfolioEventLog: PortfolioEventLog,
    private val tradeDateResolver: TradeDateResolver,
) : InstrumentEventPortfolioScope {
    override fun instruments(): Set<InstrumentId> {
        val ids = LinkedHashSet<InstrumentId>()
        ids.addAll(settledTradeQuery.instrumentIds())
        ids.addAll(activeHoldingLotQuery.instrumentIds())
        return ids
    }

    override fun firstDate(instrumentId: InstrumentId): LocalDate? {
        val dates = ArrayList<LocalDate>()
        val trades = settledTradeQuery.byInstrument(instrumentId)
        trades.mapTo(dates) { trade -> tradeDateResolver.resolve(instrumentId, trade.tradedAt) }
        val userIds = trades.mapTo(LinkedHashSet()) { it.userId }
        for (userId in userIds) {
            portfolioEventLog.byUser(userId, instrumentId).mapTo(dates) { it.eventDate }
        }
        return dates.minOrNull()
    }
}
