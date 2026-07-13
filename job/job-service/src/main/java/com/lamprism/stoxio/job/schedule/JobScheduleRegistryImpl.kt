package com.lamprism.stoxio.job.schedule

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobEventRoute
import com.lamprism.stoxio.job.JobSchedule
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleRegistry
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.job.persistence.JobScheduleEntity
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import com.lamprism.stoxio.job.trigger.JobTriggerRuleRegistry
import java.time.Instant
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * Default schedule registry. Code declarations stay in memory until the engine materializes them.
 *
 * @author RollW
 */
@Component
class JobScheduleRegistryImpl(
    private val repository: JobScheduleRepository,
    private val triggerRuleRegistry: JobTriggerRuleRegistry,
    private val identifierGenerator: IdentifierGenerator,
    private val eventPublisher: ApplicationEventPublisher,
    contributors: List<JobScheduleContributor>,
) : JobScheduleRegistry, JobScheduleMaterializer {
    private val declarationsByKey: Map<String, JobScheduleDefinition>

    init {
        val indexed = linkedMapOf<String, JobScheduleDefinition>()
        contributors.flatMap { it.schedules() }.forEach { definition ->
            validate(definition)
            val previous = indexed.putIfAbsent(definition.definitionKey, definition)
            require(previous == null) { "Duplicate job schedule definition key: ${definition.definitionKey}" }
        }
        declarationsByKey = indexed
    }

    override fun create(definition: JobScheduleDefinition): JobSchedule {
        validate(definition)
        return persistOrSync(definition, publishChange = true).toJobSchedule()
    }

    override fun ensure(definitionKey: String): JobSchedule? {
        val declaration = declarationsByKey[definitionKey] ?: return null
        return persistOrSync(declaration, publishChange = true).toJobSchedule()
    }

    override fun find(definitionKey: String): JobSchedule? {
        return repository.findByDefinitionKey(definitionKey)?.toJobSchedule()
    }

    override fun setEnabled(definitionKey: String, enabled: Boolean): JobSchedule? {
        val schedule = repository.findByDefinitionKey(definitionKey) ?: return null
        val saved = repository.settle(schedule.resourceId) { it.enabled = enabled } ?: return null
        eventPublisher.publishEvent(JobScheduleChangedEvent(saved.resourceId))
        return saved.toJobSchedule()
    }

    override fun materializeNextTimeDeclaration(before: Instant?) {
        syncMaterializedDeclarations()
        val now = Instant.now()
        val candidate = declarationsByKey.values
            .filter { it.trigger.type != JobTriggerType.EVENT }
            .filter { repository.findByDefinitionKey(it.definitionKey) == null }
            .mapNotNull { definition ->
                val firstFireAt = triggerRuleRegistry.firstFire(definition.trigger, now) ?: return@mapNotNull null
                if (before != null && firstFireAt.isAfter(before)) {
                    return@mapNotNull null
                }
                TimeDeclarationCandidate(definition = definition, firstFireAt = firstFireAt)
            }
            .minByOrNull { it.firstFireAt }
        if (candidate != null) {
            persistOrSync(candidate.definition, publishChange = false)
        }
    }

    override fun materializeEventDeclarations(event: JobEvent) {
        declarationsByKey.values
            .filter { it.trigger.type == JobTriggerType.EVENT }
            .filter { triggerRuleRegistry.matchesEvent(it.trigger, event) }
            .forEach { persistOrSync(it, publishChange = false) }
    }

    private fun syncMaterializedDeclarations() {
        declarationsByKey.values.forEach { definition ->
            val existing = repository.findByDefinitionKey(definition.definitionKey) ?: return@forEach
            sync(existing, definition, publishChange = false)
        }
    }

    private fun persistOrSync(definition: JobScheduleDefinition, publishChange: Boolean): JobScheduleEntity {
        repository.findByDefinitionKey(definition.definitionKey)?.let { existing ->
            return sync(existing, definition, publishChange)
        }
        val entity = repository.save(toEntity(definition))
        if (publishChange) {
            eventPublisher.publishEvent(JobScheduleChangedEvent(entity.resourceId))
        }
        return entity
    }

    private fun sync(
        existing: JobScheduleEntity,
        definition: JobScheduleDefinition,
        publishChange: Boolean,
    ): JobScheduleEntity {
        var changed = false
        val route = triggerRuleRegistry.eventRoute(definition.trigger)
        val saved = repository.settle(existing.resourceId) { schedule ->
            val triggerChanged = schedule.trigger != definition.trigger
            changed = updateDefinitionFields(schedule, definition, route) || changed
            if (triggerChanged && schedule.status != JobScheduleStatus.RUNNING) {
                schedule.status = JobScheduleStatus.PENDING
                schedule.nextFireAt = definition.initialFireAt
                    ?: triggerRuleRegistry.firstFire(definition.trigger, Instant.now())
            }
        } ?: existing
        if (changed && publishChange) {
            eventPublisher.publishEvent(JobScheduleChangedEvent(saved.resourceId))
        }
        return saved
    }

    private fun updateDefinitionFields(
        schedule: JobScheduleEntity,
        definition: JobScheduleDefinition,
        route: JobEventRoute?,
    ): Boolean {
        var changed = false
        if (schedule.jobKey != definition.jobKey) {
            schedule.jobKey = definition.jobKey
            changed = true
        }
        if (schedule.trigger != definition.trigger) {
            schedule.trigger = definition.trigger
            schedule.triggerType = definition.trigger.type
            changed = true
        }
        if (schedule.eventType != route?.eventType) {
            schedule.eventType = route?.eventType
            changed = true
        }
        if (schedule.eventKey != route?.eventKey) {
            schedule.eventKey = route?.eventKey
            changed = true
        }
        if (schedule.parameters != definition.parameters) {
            schedule.parameters = definition.parameters
            changed = true
        }
        if (schedule.metadata != definition.metadata) {
            schedule.metadata = definition.metadata
            changed = true
        }
        return changed
    }

    private fun toEntity(definition: JobScheduleDefinition): JobScheduleEntity {
        val route = triggerRuleRegistry.eventRoute(definition.trigger)
        val now = Instant.now()
        return JobScheduleEntity().apply {
            resourceId = identifierGenerator.nextId()
            definitionKey = definition.definitionKey
            jobKey = definition.jobKey
            enabled = true
            status = JobScheduleStatus.PENDING
            triggerType = definition.trigger.type
            eventType = route?.eventType
            eventKey = route?.eventKey
            trigger = definition.trigger
            parameters = definition.parameters
            metadata = definition.metadata
            nextFireAt = definition.initialFireAt ?: triggerRuleRegistry.firstFire(definition.trigger, now)
        }
    }

    private fun validate(definition: JobScheduleDefinition) {
        require(definition.definitionKey.isNotBlank()) { "Job schedule definition key must not be blank." }
        require(definition.jobKey.isNotBlank()) { "Job key must not be blank." }
    }

    private data class TimeDeclarationCandidate(
        val definition: JobScheduleDefinition,
        val firstFireAt: Instant,
    )
}
