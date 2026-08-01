package com.lamprism.stoxio.job.execution

import com.lamprism.stoxio.job.JobExecutor
import org.slf4j.LoggerFactory
import org.springframework.context.event.EventListener
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component

/**
 * Executes accepted work without keeping the event producer occupied.
 *
 * @author RollW
 */
@Component
class JobExecutionAcceptedListener(
    private val jobExecutor: JobExecutor,
) {
    private val logger = LoggerFactory.getLogger(JobExecutionAcceptedListener::class.java)

    @Async
    @EventListener
    fun onAccepted(event: JobExecutionAcceptedEvent) {
        runCatching { jobExecutor.execute(event.executionId) }
            .onFailure { logger.warn("Executing accepted job {} failed", event.executionId, it) }
    }
}
