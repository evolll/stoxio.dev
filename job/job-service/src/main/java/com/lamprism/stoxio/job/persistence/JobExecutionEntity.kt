package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.job.JobExecution
import com.lamprism.stoxio.job.JobExecutionMetadata
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobParameters
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobTriggerSource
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
 * Lightweight execution history for generic jobs.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "job_execution",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_job_execution_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        Index(name = "idx_job_execution_schedule_started", columnList = "schedule_id,started_at"),
        Index(name = "idx_job_execution_job_started", columnList = "job_key,started_at"),
        Index(name = "idx_job_execution_status_started", columnList = "status,started_at"),
    ],
)
class JobExecutionEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "schedule_id", nullable = false, length = 64)
    var scheduleId: String = ""

    @Column(name = "job_key", nullable = false, length = 160)
    var jobKey: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_source", nullable = false, length = 16)
    var triggerSource: JobTriggerSource = JobTriggerSource.TIME

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: JobExecutionStatus = JobExecutionStatus.RUNNING

    @Column(name = "planned_fire_at")
    var plannedFireAt: Instant? = null

    @Column(name = "started_at")
    var startedAt: Instant? = null

    @Column(name = "ended_at")
    var endedAt: Instant? = null

    @Column(name = "attempt", nullable = false)
    var attempt: Int = 1

    @Convert(converter = JobParametersConverter::class)
    @Column(name = "parameters_snapshot", nullable = false, columnDefinition = "text")
    var parametersSnapshot: JobParameters = JobParameters()

    @Convert(converter = JobResultConverter::class)
    @Column(name = "result", columnDefinition = "text")
    var result: JobResult? = null

    @Convert(converter = JobExecutionMetadataConverter::class)
    @Column(name = "metadata", nullable = false, columnDefinition = "text")
    var metadata: JobExecutionMetadata = JobExecutionMetadata()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = JobExecutionResourceKind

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

    fun toJobExecution(): JobExecution {
        return JobExecution(
            id = resourceId,
            scheduleId = scheduleId,
            jobKey = jobKey,
            triggerSource = triggerSource,
            status = status,
            plannedFireAt = plannedFireAt,
            startedAt = startedAt,
            endedAt = endedAt,
            attempt = attempt,
            parametersSnapshot = parametersSnapshot,
            result = result,
            metadata = metadata,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}
