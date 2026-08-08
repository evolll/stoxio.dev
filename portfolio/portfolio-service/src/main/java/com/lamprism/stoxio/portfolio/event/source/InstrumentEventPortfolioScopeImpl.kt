package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.ledger.PortfolioEventLog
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
    private val portfolioEventLog: PortfolioEventLog,
    private val tradeDateResolver: TradeDateResolver,
) : InstrumentEventPortfolioScope {
    override fun instrumentsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId> {
        val batchSize = limit.coerceIn(MIN_BATCH_SIZE, MAX_BATCH_SIZE)
        val tradeIds = settledTradeQuery.instrumentIdsAfter(afterInstrumentId, batchSize)
        val eventIds = portfolioEventLog.instrumentIdsAfter(afterInstrumentId, batchSize)
        return mergeInstrumentIds(tradeIds, eventIds, batchSize)
    }

    override fun firstDate(instrumentId: InstrumentId): LocalDate? {
        val firstTradeDate = settledTradeQuery.firstByInstrument(instrumentId)
            ?.let { trade -> tradeDateResolver.resolve(instrumentId, trade.tradedAt) }
        val firstEventDate = portfolioEventLog.firstByInstrument(instrumentId)?.eventDate
        return listOfNotNull(firstTradeDate, firstEventDate).minOrNull()
    }

    private fun mergeInstrumentIds(
        tradeIds: List<InstrumentId>,
        eventIds: List<InstrumentId>,
        limit: Int,
    ): List<InstrumentId> {
        val merged = ArrayList<InstrumentId>(limit)
        var tradeIndex = 0
        var eventIndex = 0
        while (merged.size < limit && (tradeIndex < tradeIds.size || eventIndex < eventIds.size)) {
            val tradeId = tradeIds.getOrNull(tradeIndex)
            val eventId = eventIds.getOrNull(eventIndex)
            when {
                tradeId == null -> {
                    merged.add(requireNotNull(eventId))
                    eventIndex++
                }

                eventId == null -> {
                    merged.add(requireNotNull(tradeId))
                    tradeIndex++
                }

                tradeId.canonical < eventId.canonical -> {
                    merged.add(tradeId)
                    tradeIndex++
                }

                eventId.canonical < tradeId.canonical -> {
                    merged.add(eventId)
                    eventIndex++
                }

                else -> {
                    merged.add(tradeId)
                    tradeIndex++
                    eventIndex++
                }
            }
        }
        return merged
    }

    companion object {
        private const val MIN_BATCH_SIZE = 1
        private const val MAX_BATCH_SIZE = 500
    }
}
