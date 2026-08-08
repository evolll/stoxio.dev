package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskComparator
import com.lamprism.stoxio.agent.schedule.TaskEventMetric
import com.lamprism.stoxio.job.JobEventMatchContext
import com.lamprism.stoxio.job.JobEventMatcherRule
import com.lamprism.stoxio.job.JobRuleConfig
import com.lamprism.stoxio.market.event.InstrumentMetricEvent
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskContributorRole
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioRiskSnapshotReadyEvent
import org.springframework.stereotype.Component

/**
 * Matches a typed numeric condition against the event payload that published its metric.
 *
 * @author RollW
 */
@Component
class InstrumentMetricJobEventMatcherRule : JobEventMatcherRule {
    override val key: String = ScheduledAgentTaskJobKeys.INSTRUMENT_METRIC_MATCHER_KEY

    override fun matches(context: JobEventMatchContext, config: JobRuleConfig): Boolean {
        val metric = metric(config) ?: return false
        val value = value(metric, context) ?: return false
        val comparator = comparator(config) ?: return false
        val threshold = threshold(config) ?: return false
        return comparator.matches(value, threshold)
    }

    private fun value(metric: TaskEventMetric, context: JobEventMatchContext): Double? = when (metric) {
        TaskEventMetric.PRICE -> (context.event.payload as? QuoteUpdatedEvent)?.quote?.last?.amount?.toDouble()
        TaskEventMetric.PORTFOLIO_CONCENTRATION_PERCENT -> portfolioSnapshot(context)
            ?.contributors
            ?.asSequence()
            ?.filter { contributor -> contributor.role == PortfolioRiskContributorRole.CONCENTRATION }
            ?.maxOfOrNull { contributor -> contributor.valuePercent }

        TaskEventMetric.PORTFOLIO_MAX_DRAWDOWN_PERCENT -> portfolioSnapshot(context)?.maxDrawdownPercent
        TaskEventMetric.PORTFOLIO_ANNUALIZED_VOLATILITY_PERCENT -> portfolioSnapshot(context)?.annualizedVolatilityPercent
        else -> (context.event.payload as? InstrumentMetricEvent)
            ?.takeIf { event -> event.metric == metric.name }
            ?.value
    }

    private fun portfolioSnapshot(context: JobEventMatchContext) =
        (context.event.payload as? PortfolioRiskSnapshotReadyEvent)?.snapshot

    private fun metric(config: JobRuleConfig): TaskEventMetric? =
        (config.values["metric"] as? String)?.let { value ->
            runCatching { TaskEventMetric.valueOf(value) }.getOrNull()
        }

    private fun comparator(config: JobRuleConfig): TaskComparator? =
        (config.values["comparator"] as? String)?.let { value ->
            runCatching { TaskComparator.valueOf(value) }.getOrNull()
        }

    private fun threshold(config: JobRuleConfig): Double? =
        (config.values["threshold"] as? Number)?.toDouble()?.takeIf { value -> value.isFinite() }
}
