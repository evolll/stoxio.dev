package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionStaleException
import com.lamprism.stoxio.portfolio.holding.availability.PositionAvailability
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolution
import com.lamprism.stoxio.portfolio.projection.PortfolioSourceChangePublisher
import com.lamprism.stoxio.portfolio.trade.persistence.TradeEntity
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import java.math.BigDecimal
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate

/**
 * Persists trade state transitions while keeping holding projections consistent.
 *
 * @author RollW
 */
@Service
class TradeStateWriter(
    private val tradeRepository: TradeRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
    private val positionAvailability: PositionAvailability,
    private val portfolioSourceChangePublisher: PortfolioSourceChangePublisher,
    private val transactionTemplate: TransactionTemplate,
) {
    fun recordPending(draft: TradeDraft): Trade {
        return transactionTemplate.execute {
            savePending(draft)
        }
    }

    fun recordPendingFx(
        draft: TradeDraft,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
    ): Trade {
        return transactionTemplate.execute {
            savePendingFx(draft, priceResolution, nativeCurrency)
        }
    }

    fun recordSettled(
        draft: TradeDraft,
        quantity: BigDecimal,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
        fxRate: BigDecimal,
    ): Trade {
        repeat(MAX_PROJECTION_RETRIES) {
            val sourceVersion = holdingLotProjectionGate.ensureCurrent(draft.userId, draft.instrumentId)
            try {
                return transactionTemplate.execute {
                    recordSettledInTransaction(
                        draft = draft,
                        quantity = quantity,
                        priceResolution = priceResolution,
                        nativeCurrency = nativeCurrency,
                        fxRate = fxRate,
                        sourceVersion = sourceVersion,
                    )
                }
            } catch (_: HoldingLotProjectionStaleException) {
                // A source mutation committed between the read snapshot and the position lock.
            }
        }
        throw HoldingLotProjectionStaleException(draft.userId, draft.instrumentId)
    }

    fun markPendingPriceResolved(
        resourceId: String,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
    ): Boolean {
        return transactionTemplate.execute {
            val entity = tradeRepository.findByResourceId(resourceId) ?: return@execute false
            if (entity.status != TradeStatus.PENDING_PRICE) {
                return@execute false
            }
            entity.status = TradeStatus.PENDING_FX
            entity.price = priceResolution.price
            entity.priceCurrency = nativeCurrency
            entity.priceSource = priceResolution.source
            tradeRepository.save(entity)
            true
        }
    }

    fun settlePending(settlement: PendingTradeSettlement): Boolean {
        repeat(MAX_PROJECTION_RETRIES) {
            val sourceVersion = holdingLotProjectionGate.ensureCurrent(settlement.userId, settlement.instrumentId)
            try {
                return transactionTemplate.execute {
                    settlePendingInTransaction(settlement, sourceVersion)
                }
            } catch (_: HoldingLotProjectionStaleException) {
                // A source mutation committed between the read snapshot and the position lock.
            }
        }
        throw HoldingLotProjectionStaleException(settlement.userId, settlement.instrumentId)
    }

    private fun recordSettledInTransaction(
        draft: TradeDraft,
        quantity: BigDecimal,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
        fxRate: BigDecimal,
        sourceVersion: Instant,
    ): Trade {
        holdingLotProjectionGate.lockForMutation(draft.userId, draft.instrumentId, sourceVersion)
        requireSellable(draft.userId, draft.instrumentId, draft.side, quantity)
        val trade = saveSettled(draft, quantity, priceResolution, nativeCurrency, fxRate)
        portfolioSourceChangePublisher.publish(draft.userId, draft.instrumentId, true)
        return trade
    }

    private fun settlePendingInTransaction(settlement: PendingTradeSettlement, sourceVersion: Instant): Boolean {
        holdingLotProjectionGate.lockForMutation(settlement.userId, settlement.instrumentId, sourceVersion)
        val entity = tradeRepository.findByResourceId(settlement.resourceId) ?: return false
        if (entity.status != TradeStatus.PENDING_PRICE && entity.status != TradeStatus.PENDING_FX) {
            return false
        }
        requireSellable(settlement.userId, settlement.instrumentId, settlement.side, settlement.quantity)
        entity.status = TradeStatus.SETTLED
        entity.quantity = settlement.quantity
        entity.price = settlement.priceResolution.price
        entity.priceCurrency = settlement.nativeCurrency
        entity.priceSource = settlement.priceResolution.source
        entity.fxRate = settlement.fxRate
        tradeRepository.save(entity)
        portfolioSourceChangePublisher.publish(settlement.userId, settlement.instrumentId, true)
        return true
    }

    private fun savePending(draft: TradeDraft): Trade {
        return tradeRepository.save(newEntity(draft, TradeStatus.PENDING_PRICE)).toTrade()
    }

    private fun savePendingFx(
        draft: TradeDraft,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
    ): Trade {
        val entity = newEntity(draft, TradeStatus.PENDING_FX)
        entity.price = priceResolution.price
        entity.priceCurrency = nativeCurrency
        entity.priceSource = priceResolution.source
        return tradeRepository.save(entity).toTrade()
    }

    private fun saveSettled(
        draft: TradeDraft,
        quantity: BigDecimal,
        priceResolution: TradePriceResolution,
        nativeCurrency: String,
        fxRate: BigDecimal,
    ): Trade {
        val entity = newEntity(draft, TradeStatus.SETTLED)
        entity.quantity = quantity
        entity.price = priceResolution.price
        entity.priceCurrency = nativeCurrency
        entity.priceSource = priceResolution.source
        entity.fxRate = fxRate
        return tradeRepository.save(entity).toTrade()
    }

    private fun newEntity(draft: TradeDraft, status: TradeStatus): TradeEntity {
        return TradeEntity().apply {
            resourceId = identifierGenerator.nextId()
            userId = draft.userId
            instrumentId = draft.instrumentId.canonical
            side = draft.side
            this.status = status
            amount = draft.amount.amount
            inputCurrency = draft.amount.currency
            quantity = draft.quantity
            feeDetail = draft.feeDetail
            tradedAt = draft.tradedAt
        }
    }

    private fun requireSellable(
        userId: Long,
        instrumentId: InstrumentId,
        side: TradeSide,
        quantity: BigDecimal,
    ) {
        if (side != TradeSide.SELL) {
            return
        }
        positionAvailability.requireSellable(userId, instrumentId, quantity)
    }

    companion object {
        private const val MAX_PROJECTION_RETRIES = 3
    }
}
