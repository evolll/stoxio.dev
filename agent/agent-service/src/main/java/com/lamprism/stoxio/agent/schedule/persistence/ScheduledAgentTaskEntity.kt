package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.agent.schedule.TaskAction
import com.lamprism.stoxio.agent.schedule.TaskActionType
import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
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
 * A user's scheduled agent task: a [trigger] (when/what fires it) paired with an [action] (what it
 * does). The two are independent axes — a time or event trigger drives either a zero-LLM
 * [TaskAction.staticNotify] or a headless [TaskAction.agentRun].
 *
 * The table is the single source of truth for the schedule. The in-memory timer that "sleeps until
 * [nextFireAt]" holds no durable state: on restart the schedule is rebuilt entirely from these rows
 * (re-arm enabled+PENDING tasks, reconcile any whose [nextFireAt] has passed), so a crash at any
 * moment loses nothing.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "scheduled_agent_task",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_scheduled_agent_task_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        Index(name = "idx_scheduled_task_user", columnList = "user_id"),
        // The arming query: enabled tasks due to fire, ordered by when. status is included so the
        // reconcile sweep can find PENDING-but-overdue rows without a separate scan.
        Index(name = "idx_scheduled_task_due", columnList = "enabled, status, next_fire_at"),
        // The event path looks up active EVENT-trigger tasks for the instrument that just updated.
        Index(name = "idx_scheduled_task_event", columnList = "enabled, trigger_type, event_key"),
    ],
)
class ScheduledAgentTaskEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "title", nullable = false, length = 256)
    var title: String = ""

    @Column(name = "enabled", nullable = false)
    var enabled: Boolean = true

    /**
     * Denormalized copy of [trigger]'s type, indexed so the event path and the arming query can
     * filter without parsing the JSON. Kept in sync whenever [trigger] is set.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, length = 16)
    var triggerType: TaskTriggerType = TaskTriggerType.ONCE

    @Convert(converter = TaskTriggerConverter::class)
    @Column(name = "trigger", columnDefinition = "text", nullable = false)
    var trigger: TaskTrigger = TaskTrigger(type = triggerType)

    /**
     * Denormalized routing key for EVENT triggers (e.g. an instrumentId), indexed so a domain event
     * can find the tasks watching it. Null for time triggers.
     */
    @Column(name = "event_key", length = 128)
    var eventKey: String? = null

    @Convert(converter = TaskActionConverter::class)
    @Column(name = "action", columnDefinition = "text", nullable = false)
    var action: TaskAction = TaskAction(type = TaskActionType.STATIC_NOTIFY)

    @Convert(converter = DeliverySpecConverter::class)
    @Column(name = "delivery", columnDefinition = "text", nullable = false)
    var delivery: DeliverySpec = DeliverySpec()

    /**
     * Legacy conversation pointer kept for older rows. New AGENT_RUN fires create one conversation per
     * run and return that conversation through the notification.
     */
    @Column(name = "conversation_id", length = 64)
    var conversationId: String? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    var status: ScheduledTaskStatus = ScheduledTaskStatus.PENDING

    /** When this task should next fire. Null for an EVENT task (no timer) or a terminal task. */
    @Column(name = "next_fire_at")
    var nextFireAt: Instant? = null

    @Column(name = "last_fired_at")
    var lastFiredAt: Instant? = null

    @Column(name = "run_count", nullable = false)
    var runCount: Int = 0

    /** Guardrail: archive after this many runs. Null = unbounded (still bounded by [expiresAt]). */
    @Column(name = "max_runs")
    var maxRuns: Int? = null

    /** Guardrail: archive once past this instant. Recurring tasks default to a bounded horizon. */
    @Column(name = "expires_at")
    var expiresAt: Instant? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = ScheduledAgentTaskResourceKind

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
}
