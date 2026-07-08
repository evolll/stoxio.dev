package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.job.JobParameters
import com.lamprism.stoxio.job.JobSchedule
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Durable trigger and runtime state for a generic job schedule.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "job_schedule",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_job_schedule_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(name = "uk_job_schedule_definition_key", columnNames = ["definition_key"]),
    ],
    indexes = [
        Index(name = "idx_job_schedule_due", columnList = "enabled,status,next_fire_at"),
        Index(name = "idx_job_schedule_event", columnList = "enabled,trigger_type,event_type,event_key"),
        Index(name = "idx_job_schedule_job_key", columnList = "job_key"),
    ],
)
class JobScheduleEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "definition_key", nullable = false, length = 160, unique = true)
    var definitionKey: String = ""

    @Column(name = "job_key", nullable = false, length = 160)
    var jobKey: String = ""

    @Column(name = "enabled", nullable = false)
    var enabled: Boolean = true

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: JobScheduleStatus = JobScheduleStatus.PENDING

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, length = 16)
    var triggerType: JobTriggerType = JobTriggerType.ONCE

    @Column(name = "event_type", length = 96)
    var eventType: String? = null

    @Column(name = "event_key", length = 160)
    var eventKey: String? = null

    @Convert(converter = JobTriggerConverter::class)
    @Column(name = "trigger", nullable = false, columnDefinition = "text")
    var trigger: JobTrigger = JobTrigger(type = triggerType)

    @Convert(converter = JobParametersConverter::class)
    @Column(name = "parameters", nullable = false, columnDefinition = "text")
    var parameters: JobParameters = JobParameters()

    @Convert(converter = JobScheduleMetadataConverter::class)
    @Column(name = "metadata", nullable = false, columnDefinition = "text")
    var metadata: JobScheduleMetadata = JobScheduleMetadata()

    @Column(name = "next_fire_at")
    var nextFireAt: Instant? = null

    @Column(name = "last_fired_at")
    var lastFiredAt: Instant? = null

    @Column(name = "run_count", nullable = false)
    var runCount: Int = 0

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = JobScheduleResourceKind

    @PrePersist
    fun onCreate() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun onUpdate() {
        updatedAt = Instant.now()
    }

    fun toJobSchedule(): JobSchedule {
        return JobSchedule(
            id = resourceId,
            definitionKey = definitionKey,
            jobKey = jobKey,
            enabled = enabled,
            status = status,
            trigger = trigger,
            parameters = parameters,
            metadata = metadata,
            nextFireAt = nextFireAt,
            lastFiredAt = lastFiredAt,
            runCount = runCount,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}
