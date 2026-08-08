package com.lamprism.stoxio.job.event

import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventGateway
import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.execution.JobExecutionAcceptedEvent
import com.lamprism.stoxio.job.persistence.JobScheduleEntity
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import com.lamprism.stoxio.job.schedule.JobScheduleMaterializer
import com.lamprism.stoxio.job.trigger.JobTriggerRuleRegistry
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * Dispatches generic events to matching event-triggered job schedules.
 *
 * @author RollW
 */
@Component
class JobEventDispatcher(
    private val scheduleMaterializer: JobScheduleMaterializer,
    private val scheduleRepository: JobScheduleRepository,
    private val triggerRuleRegistry: JobTriggerRuleRegistry,
    private val jobExecutor: JobExecutor,
    private val eventPublisher: ApplicationEventPublisher,
) : JobEventGateway {
    private val logger = LoggerFactory.getLogger(JobEventDispatcher::class.java)

    override fun publish(event: JobEvent) {
        scheduleMaterializer.materializeEventDeclarations(event)
        var cursor: JobScheduleEntity? = null
        while (true) {
            val schedules = scheduleRepository.findEventScheduleBatch(
                event.type,
                event.key,
                cursor,
                EVENT_BATCH_SIZE,
            )
            if (schedules.isEmpty()) {
                return
            }
            schedules
                .filter { triggerRuleRegistry.matchesEvent(it.trigger, event) }
                .forEach { schedule ->
                    runCatching { jobExecutor.accept(schedule.resourceId, JobTriggerSource.EVENT) }
                        .onSuccess { execution ->
                            execution?.let { eventPublisher.publishEvent(JobExecutionAcceptedEvent(it.id)) }
                        }
                        .onFailure { logger.warn("Accepting event job schedule {} failed", schedule.resourceId, it) }
                }
            cursor = schedules.last()
            if (schedules.size < EVENT_BATCH_SIZE) {
                return
            }
        }
    }

    companion object {
        private const val EVENT_BATCH_SIZE = 100
    }
}
