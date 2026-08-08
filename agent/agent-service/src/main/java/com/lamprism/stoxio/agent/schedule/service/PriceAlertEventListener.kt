package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventGateway
import com.lamprism.stoxio.market.event.FundSubscriptionRuleUpdatedEvent
import com.lamprism.stoxio.market.event.InstrumentMetricEvent
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import com.lamprism.stoxio.market.facts.FundPurchaseAvailability
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskSnapshotReadyEvent
import java.time.Clock
import java.time.ZoneOffset
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service

/**
 * Bridges market quote updates into the generic job event gateway.
 *
 * @author RollW
 */
@Service
class PriceAlertEventListener(
    private val jobEventGateway: JobEventGateway,
    private val clock: Clock,
) {
    @EventListener
    fun onQuoteUpdated(event: QuoteUpdatedEvent) {
        jobEventGateway.publish(
            JobEvent(
                type = TaskTrigger.EVENT_QUOTE_UPDATED,
                key = event.instrumentId,
                occurredAt = clock.instant(),
                payload = event,
            ),
        )
    }

    @Async
    @EventListener
    fun onInstrumentMetricUpdated(event: InstrumentMetricEvent) {
        jobEventGateway.publish(
            JobEvent(
                type = TaskTrigger.EVENT_INSTRUMENT_METRIC_UPDATED,
                key = event.instrumentId,
                occurredAt = clock.instant(),
                payload = event,
            ),
        )
    }

    @Async
    @EventListener
    fun onFundSubscriptionRuleUpdated(event: FundSubscriptionRuleUpdatedEvent) {
        publishInstrumentMetric(
            event.instrumentId,
            "FUND_PURCHASE_OPEN",
            if (event.current.purchaseAvailability == FundPurchaseAvailability.OPEN) 1.0 else 0.0,
        )
        event.current.dailyPurchaseLimit?.let { limit ->
            publishInstrumentMetric(event.instrumentId, "FUND_DAILY_PURCHASE_LIMIT", limit.amount.toDouble())
        }
    }

    @Async
    @EventListener
    fun onPortfolioRiskSnapshotReady(event: PortfolioRiskSnapshotReadyEvent) {
        jobEventGateway.publish(
            JobEvent(
                type = TaskTrigger.EVENT_PORTFOLIO_RISK_UPDATED,
                key = event.userId.toString(),
                occurredAt = clock.instant(),
                payload = event,
            ),
        )
    }

    private fun publishInstrumentMetric(instrumentId: String, metric: String, value: Double) {
        val occurredAt = clock.instant()
        jobEventGateway.publish(
            JobEvent(
                type = TaskTrigger.EVENT_INSTRUMENT_METRIC_UPDATED,
                key = instrumentId,
                occurredAt = occurredAt,
                payload = InstrumentMetricEvent(
                    instrumentId,
                    metric,
                    value,
                    occurredAt.atZone(ZoneOffset.UTC).toLocalDate()
                ),
            ),
        )
    }
}
