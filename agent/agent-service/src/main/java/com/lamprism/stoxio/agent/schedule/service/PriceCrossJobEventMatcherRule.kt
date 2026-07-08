package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskComparator
import com.lamprism.stoxio.job.JobEventMatchContext
import com.lamprism.stoxio.job.JobEventMatcherRule
import com.lamprism.stoxio.job.JobRuleConfig
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import org.springframework.stereotype.Component

/**
 * Matches quote update events against an agent price-cross trigger.
 *
 * @author RollW
 */
@Component
class PriceCrossJobEventMatcherRule : JobEventMatcherRule {
    override val key: String = ScheduledAgentTaskJobKeys.PRICE_CROSS_MATCHER_KEY

    override fun matches(context: JobEventMatchContext, config: JobRuleConfig): Boolean {
        val quoteUpdated = context.event.payload as? QuoteUpdatedEvent ?: return false
        val comparator = comparator(config) ?: return false
        val threshold = threshold(config) ?: return false
        val price = quoteUpdated.quote.last.amount.toDouble()
        return comparator.matches(price, threshold)
    }

    private fun comparator(config: JobRuleConfig): TaskComparator? {
        val raw = config.values["comparator"] as? String ?: return null
        return runCatching { TaskComparator.valueOf(raw) }.getOrNull()
    }

    private fun threshold(config: JobRuleConfig): Double? {
        val raw = config.values["threshold"] ?: return null
        if (raw is Number) {
            return raw.toDouble()
        }
        return null
    }
}
