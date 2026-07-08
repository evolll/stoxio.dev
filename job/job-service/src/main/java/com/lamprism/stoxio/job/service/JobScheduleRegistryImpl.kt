package com.lamprism.stoxio.job.service

import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.job.JobEvent
import com.lamprism.stoxio.job.JobSchedule
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleRegistry
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.job.persistence.JobScheduleEntity
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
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
) : JobScheduleRegistry {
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
        return persistIfAbsent(definition, publishChange = true).toJobSchedule()
    }

    override fun ensure(definitionKey: String): JobSchedule? {
        repository.findByDefinitionKey(definitionKey)?.let { return it.toJobSchedule() }
        val declaration = declarationsByKey[definitionKey] ?: return null
        return persistIfAbsent(declaration, publishChange = true).toJobSchedule()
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

    fun materializeNextTimeDeclaration(before: Instant?) {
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
            persistIfAbsent(candidate.definition, publishChange = false)
        }
    }

    fun materializeEventDeclarations(event: JobEvent) {
        declarationsByKey.values
            .filter { it.trigger.type == JobTriggerType.EVENT }
            .filter { triggerRuleRegistry.matchesEvent(it.trigger, event) }
            .forEach { persistIfAbsent(it, publishChange = false) }
    }

    private fun persistIfAbsent(definition: JobScheduleDefinition, publishChange: Boolean): JobScheduleEntity {
        repository.findByDefinitionKey(definition.definitionKey)?.let { return it }
        val entity = repository.save(toEntity(definition))
        if (publishChange) {
            eventPublisher.publishEvent(JobScheduleChangedEvent(entity.resourceId))
        }
        return entity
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
