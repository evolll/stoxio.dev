package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.portfolio.PortfolioErrorCode
import com.lamprism.stoxio.portfolio.holding.pricing.TradePricingPolicy
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionStaleException
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanExecutionRepository
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanRepository
import com.lamprism.stoxio.portfolio.trade.InstrumentWatchCollector
import com.lamprism.stoxio.portfolio.trade.TradePlacementPreparer
import com.lamprism.stoxio.portfolio.trade.TradePlacementRequest
import com.lamprism.stoxio.portfolio.trade.TradePreparation
import com.lamprism.stoxio.portfolio.trade.TradeStateWriter
import com.lamprism.stoxio.portfolio.trade.TradeStatus
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate

/**
 * Converts due executions into source-independent portfolio trades.
 *
 * @author RollW
 */
@Component
class InvestmentPlanExecutionProcessor(
    private val planRepository: InvestmentPlanRepository,
    private val executionRepository: InvestmentPlanExecutionRepository,
    private val tradePlacementPreparer: TradePlacementPreparer,
    private val tradeStateWriter: TradeStateWriter,
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
    private val instrumentPolicy: InvestmentPlanInstrumentPolicy,
    private val instrumentWatchCollector: InstrumentWatchCollector,
    private val transactionTemplate: TransactionTemplate,
) {
    private val logger = LoggerFactory.getLogger(InvestmentPlanExecutionProcessor::class.java)

    fun processDue(now: Instant, limit: Int): Int {
        var created = 0
        for (execution in executionRepository.findPendingDue(now, limit)) {
            val result = process(execution)
            if (result) {
                created++
            }
        }
        return created
    }

    private fun process(execution: InvestmentPlanExecutionEntity): Boolean {
        val plan = planRepository.findByResourceId(execution.planResourceId)
        if (plan == null) {
            markFailed(
                execution.resourceId,
                InvestmentPlanFailureReason.BUSINESS_ERROR,
                InvestmentPlanFailureDetails(instrumentId = execution.ruleSnapshot.instrumentId),
            )
            return false
        }
        val instrumentId = runCatching { InstrumentId.parse(execution.ruleSnapshot.instrumentId) }
            .getOrElse {
                markFailed(
                    execution.resourceId,
                    InvestmentPlanFailureReason.INVALID_CONFIGURATION,
                    InvestmentPlanFailureDetails(instrumentId = execution.ruleSnapshot.instrumentId),
                )
                return false
            }
        val preparation = try {
            instrumentPolicy.requireSupported(instrumentId)
            tradePlacementPreparer.prepare(
                TradePlacementRequest(
                    userId = plan.userId,
                    instrumentId = instrumentId,
                    amount = execution.ruleSnapshot.amount,
                    tradedAt = execution.scheduledAt
                        .atZone(MarketRegion.of(instrumentId.region).zoneId)
                        .toOffsetDateTime(),
                    pricingPolicy = TradePricingPolicy.SCHEDULED_INTRADAY,
                ),
            )
        } catch (cause: StoxioException) {
            if (isTemporary(cause)) {
                logger.debug("Investment plan execution {} remains pending", execution.resourceId)
                return false
            }
            markFailed(
                execution.resourceId,
                failureReasonOf(cause),
                InvestmentPlanFailureDetails(
                    errorCode = cause.getErrorCode().code,
                    instrumentId = instrumentId.canonical,
                ),
            )
            return false
        } catch (cause: RuntimeException) {
            markFailed(
                execution.resourceId,
                InvestmentPlanFailureReason.BUSINESS_ERROR,
                InvestmentPlanFailureDetails(instrumentId = instrumentId.canonical),
            )
            logger.info("Investment plan execution {} failed", execution.resourceId, cause)
            return false
        }
        return try {
            associateTrade(execution.resourceId, preparation)
        } catch (_: HoldingLotProjectionStaleException) {
            logger.debug("Investment plan execution {} deferred for a fresh holding projection", execution.resourceId)
            false
        } catch (cause: RuntimeException) {
            logger.info("Investment plan execution {} was not committed", execution.resourceId, cause)
            false
        }
    }

    private fun associateTrade(executionId: String, preparation: TradePreparation): Boolean {
        val sourceVersion = if (preparation.status == TradeStatus.SETTLED) {
            holdingLotProjectionGate.ensureCurrent(preparation.draft.userId, preparation.instrumentId)
        } else {
            null
        }
        val trade = transactionTemplate.execute {
            val execution = executionRepository.findByResourceIdForUpdate(executionId) ?: return@execute null
            if (execution.status != InvestmentPlanExecutionStatus.PENDING) {
                return@execute null
            }
            val createdTrade = tradeStateWriter.writeInTransaction(preparation, sourceVersion)
            execution.status = InvestmentPlanExecutionStatus.CREATED
            execution.tradeResourceId = createdTrade.id
            execution.failureReason = null
            execution.failureDetails = null
            executionRepository.save(execution)
            createdTrade
        } ?: return false
        if (trade.status == TradeStatus.SETTLED) {
            instrumentWatchCollector.collect(trade.instrumentId)
        }
        return true
    }

    private fun markFailed(
        executionId: String,
        reason: InvestmentPlanFailureReason,
        details: InvestmentPlanFailureDetails,
    ) {
        transactionTemplate.execute {
            val execution = executionRepository.findByResourceIdForUpdate(executionId) ?: return@execute
            if (execution.status != InvestmentPlanExecutionStatus.PENDING) {
                return@execute
            }
            execution.status = InvestmentPlanExecutionStatus.FAILED
            execution.failureReason = reason
            execution.failureDetails = details
            executionRepository.save(execution)
        }
    }

    private fun isTemporary(cause: StoxioException): Boolean {
        val code = cause.getErrorCode()
        return code == PortfolioErrorCode.ERROR_PRICE_UNAVAILABLE ||
                code == PortfolioErrorCode.ERROR_FX_RATE_UNAVAILABLE
    }

    private fun failureReasonOf(cause: StoxioException): InvestmentPlanFailureReason {
        return when (cause.getErrorCode()) {
            PortfolioErrorCode.ERROR_INVALID_INVESTMENT_PLAN -> InvestmentPlanFailureReason.INVALID_CONFIGURATION
            PortfolioErrorCode.ERROR_UNSUPPORTED_INVESTMENT_PLAN_INSTRUMENT,
            PortfolioErrorCode.ERROR_INSTRUMENT_NOT_HOLDABLE -> InvestmentPlanFailureReason.UNSUPPORTED_INSTRUMENT

            PortfolioErrorCode.ERROR_TRADE_RESTRICTED -> InvestmentPlanFailureReason.TRADE_RESTRICTED
            PortfolioErrorCode.ERROR_INVALID_FEE -> InvestmentPlanFailureReason.INVALID_FEE
            PortfolioErrorCode.ERROR_INVALID_TRADE_REQUEST -> InvestmentPlanFailureReason.INVALID_TRADE_REQUEST
            else -> InvestmentPlanFailureReason.BUSINESS_ERROR
        }
    }
}
