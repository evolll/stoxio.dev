package com.lamprism.stoxio.job.service

import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventGateway
import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Dispatches generic events to matching event-triggered job schedules.
 *
 * @author RollW
 */
@Component
class JobEventDispatcher(
    private val scheduleRegistry: JobScheduleRegistryImpl,
    private val scheduleRepository: JobScheduleRepository,
    private val triggerRuleRegistry: JobTriggerRuleRegistry,
    private val jobExecutor: JobExecutor,
) : JobEventGateway {
    private val logger = LoggerFactory.getLogger(JobEventDispatcher::class.java)

    override fun publish(event: JobEvent) {
        scheduleRegistry.materializeEventDeclarations(event)
        val schedules = scheduleRepository.findEventSchedules(event.type, event.key)
            .filter { triggerRuleRegistry.matchesEvent(it.trigger, event) }
        schedules.forEach { schedule ->
            runCatching { jobExecutor.fire(schedule.resourceId, JobTriggerSource.EVENT) }
                .onFailure { logger.warn("Firing event job schedule {} failed", schedule.resourceId, it) }
        }
    }
}
