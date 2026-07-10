package com.lamprism.stoxio.agent.schedule

import java.time.Instant

/**
 * A scheduled task as exposed to callers (REST, agent tools). A read view over the entity, free of
 * persistence concerns.
 *
 * @author RollW
 */
data class ScheduledTaskView(
    val id: String,
    val userId: Long,
    val title: String,
    val enabled: Boolean,
    val trigger: TaskTrigger,
    val action: TaskAction,
    val delivery: DeliverySpec,
    val conversationId: String?,
    val lastRun: ScheduledTaskRun? = null,
    val status: ScheduledTaskStatus,
    val nextFireAt: Instant?,
    val lastFiredAt: Instant?,
    val runCount: Int,
    val maxRuns: Int?,
    val expiresAt: Instant?,
)
