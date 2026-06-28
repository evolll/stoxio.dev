package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Service

/**
 * The event path for price-cross scheduled tasks. When a quote is refreshed, this checks the cheap
 * predicate (latest price vs threshold) for ONLY the instrument that just updated, then fires the
 * matching EVENT tasks. No polling and no full-table scan: the candidate set is the handful of tasks
 * routed under this instrument's id.
 *
 * Runs [Async] so a slow fire (a STATIC_NOTIFY push, or an AGENT_RUN) never blocks the collector that
 * published the event. Each matched task goes through [TaskExecutor.fire], which claims it, so a task
 * that matches on several consecutive quotes does not double-fire while still RUNNING.
 *
 * @author RollW
 */
@Service
class PriceAlertEventListener(
    private val repository: ScheduledAgentTaskRepository,
    private val taskExecutor: TaskExecutor,
) {

    private val logger = LoggerFactory.getLogger(PriceAlertEventListener::class.java)

    @Async
    @EventListener
    fun onQuoteUpdated(event: QuoteUpdatedEvent) {
        val tasks = repository.findEventTasks(event.instrumentId)
        if (tasks.isEmpty()) {
            return
        }
        val price = event.quote.last.amount.toDouble()
        tasks.forEach { task ->
            if (matches(task, price)) {
                runCatching { taskExecutor.fire(task.resourceId) }
                    .onFailure { logger.warn("Firing price-alert task {} failed", task.resourceId, it) }
            }
        }
    }

    /**
     * True when [task]'s price-cross predicate holds at [price]. A task missing its comparator or
     * threshold (malformed) never matches, rather than firing spuriously.
     */
    private fun matches(task: ScheduledAgentTaskEntity, price: Double): Boolean {
        val trigger = task.trigger
        val comparator = trigger.comparator ?: return false
        val threshold = trigger.threshold ?: return false
        return comparator.matches(price, threshold)
    }
}
