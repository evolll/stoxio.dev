package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import com.lamprism.stoxio.job.JobScheduleRegistry
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/**
 * Registers already-persisted active agent tasks into the generic job schedule table.
 *
 * @author RollW
 */
@Component
class ScheduledAgentTaskJobScheduleRegistrar(
    private val repository: ScheduledAgentTaskRepository,
    private val scheduleFactory: ScheduledAgentTaskJobScheduleFactory,
    private val jobScheduleRegistry: JobScheduleRegistry,
) {
    private val logger = LoggerFactory.getLogger(ScheduledAgentTaskJobScheduleRegistrar::class.java)

    @EventListener(ApplicationReadyEvent::class)
    fun onReady() {
        val tasks = repository.findActive()
        if (tasks.isEmpty()) {
            return
        }
        tasks.forEach { task ->
            val definition = scheduleFactory.createDefinition(task)
            runCatching {
                jobScheduleRegistry.create(definition)
                jobScheduleRegistry.setEnabled(definition.definitionKey, true)
            }
                .onFailure { logger.warn("Failed to register agent task {} as a job schedule", task.resourceId, it) }
        }
    }
}
