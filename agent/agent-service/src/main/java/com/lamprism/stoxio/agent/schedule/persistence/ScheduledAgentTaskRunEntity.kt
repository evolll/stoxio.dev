package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.schedule.ScheduledTaskRun
import com.lamprism.stoxio.agent.schedule.TaskNotificationDelivery
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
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
 * Per-run business projection for agent scheduled tasks.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "agent_scheduled_task_run",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_agent_scheduled_task_run_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        Index(name = "idx_agent_scheduled_task_run_task", columnList = "task_id,created_at"),
        Index(name = "idx_agent_scheduled_task_run_execution", columnList = "job_execution_id"),
    ],
)
class ScheduledAgentTaskRunEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "task_id", nullable = false, length = 64)
    var taskId: String = ""

    @Column(name = "job_execution_id", nullable = false, length = 64)
    var jobExecutionId: String = ""

    @Column(name = "conversation_id", length = 64)
    var conversationId: String? = null

    @Column(name = "title", nullable = false, length = 256)
    var title: String = ""

    @Column(name = "summary", columnDefinition = "text")
    var summary: String? = null

    @Convert(converter = TaskNotificationDeliveryConverter::class)
    @Column(name = "notification", columnDefinition = "text")
    var notification: TaskNotificationDelivery? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = ScheduledAgentTaskRunResourceKind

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

    fun toScheduledTaskRun(): ScheduledTaskRun {
        return ScheduledTaskRun(
            id = resourceId,
            taskId = taskId,
            jobExecutionId = jobExecutionId,
            conversationId = conversationId,
            title = title,
            summary = summary,
            notification = notification,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }
}
