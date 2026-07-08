package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventGateway
import com.lamprism.stoxio.market.event.QuoteUpdatedEvent
import java.time.Clock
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
    @Async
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
}
