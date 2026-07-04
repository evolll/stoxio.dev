package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionFeed
import com.lamprism.stoxio.market.corporate.CorporateActionType
import com.lamprism.stoxio.portfolio.event.persistence.PortfolioEventRepository
import com.lamprism.stoxio.portfolio.holding.persistence.HoldingRepository
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

/**
 * Synchronizes market corporate actions into instrument events for portfolio-held instruments.
 *
 * @author RollW
 */
@Component
class InstrumentEventSyncJob(
    private val corporateActionFeed: CorporateActionFeed,
    private val instrumentEventProvider: InstrumentEventProvider,
    private val tradeRepository: TradeRepository,
    private val holdingRepository: HoldingRepository,
    private val portfolioEventRepository: PortfolioEventRepository,
    private val tradeDateResolver: TradeDateResolver,
) {

    private val log = LoggerFactory.getLogger(InstrumentEventSyncJob::class.java)

    @Scheduled(cron = "0 5 7 * * ?", zone = "Asia/Shanghai")
    fun syncPortfolioInstrumentEvents() {
        val instruments = portfolioInstruments()
        for (instrumentId in instruments) {
            syncInstrument(instrumentId)
        }
    }

    private fun syncInstrument(instrumentId: InstrumentId) {
        val fromDate = firstPortfolioDate(instrumentId) ?: return
        val actions = corporateActionFeed.fetchCorporateActions(instrumentId, fromDate)
        for (action in actions) {
            upsertInstrumentEvent(action)
        }
        if (actions.isNotEmpty()) {
            log.info("Synchronized {} instrument events for {}", actions.size, instrumentId.canonical)
        }
    }

    private fun portfolioInstruments(): Set<InstrumentId> {
        val ids = LinkedHashSet<InstrumentId>()
        ids.addAll(tradeRepository.findSettledInstrumentIds())
        ids.addAll(holdingRepository.findActiveInstrumentIds())
        return ids
    }

    private fun firstPortfolioDate(instrumentId: InstrumentId): LocalDate? {
        val dates = ArrayList<LocalDate>()
        val trades = tradeRepository.findSettledByInstrument(instrumentId).map { it.toTrade() }
        trades.mapTo(dates) { trade -> marketDateOf(instrumentId, trade) }
        val userIds = trades.mapTo(LinkedHashSet()) { it.userId }
        for (userId in userIds) {
            portfolioEventRepository.findByUser(userId, instrumentId).mapTo(dates) { it.eventDate }
        }
        return dates.minOrNull()
    }

    private fun upsertInstrumentEvent(action: CorporateAction) {
        val type = instrumentEventTypeOf(action) ?: return
        val payload = payloadOf(action) ?: return
        instrumentEventProvider.upsert(
            source = action.source,
            sourceEventKey = action.sourceEventKey,
            instrumentId = action.instrumentId,
            type = type,
            eventDate = action.eventDate,
            eligibilityDate = action.eligibilityDate,
            effectiveDate = action.effectiveDate,
            payload = payload,
        )
    }

    private fun instrumentEventTypeOf(action: CorporateAction): InstrumentEventType? {
        if (action.type == CorporateActionType.CASH_DIVIDEND) {
            return InstrumentEventType.CASH_DIVIDEND
        }
        if (action.type == CorporateActionType.SPLIT) {
            val numerator = action.splitNumerator ?: return null
            val denominator = action.splitDenominator ?: return null
            if (numerator < denominator) {
                return InstrumentEventType.REVERSE_SPLIT
            }
            return InstrumentEventType.SPLIT
        }
        return null
    }

    private fun payloadOf(action: CorporateAction): InstrumentEventPayload? {
        if (action.type == CorporateActionType.CASH_DIVIDEND) {
            val cash = action.cashPerUnit ?: return null
            return cashDividend(cash)
        }
        if (action.type == CorporateActionType.SPLIT) {
            val numerator = action.splitNumerator ?: return null
            val denominator = action.splitDenominator ?: return null
            return SplitPayload(
                type = splitTypeOf(numerator, denominator),
                numerator = numerator,
                denominator = denominator,
            )
        }
        return null
    }

    private fun splitTypeOf(numerator: BigDecimal, denominator: BigDecimal): InstrumentEventType {
        if (numerator < denominator) {
            return InstrumentEventType.REVERSE_SPLIT
        }
        return InstrumentEventType.SPLIT
    }

    private fun cashDividend(cash: Money): CashDividendPayload? {
        if (cash.isZero()) {
            return null
        }
        return CashDividendPayload(cash = cash)
    }

    private fun marketDateOf(instrumentId: InstrumentId, trade: Trade): LocalDate {
        return tradeDateResolver.resolve(instrumentId, trade.tradedAt)
    }
}
