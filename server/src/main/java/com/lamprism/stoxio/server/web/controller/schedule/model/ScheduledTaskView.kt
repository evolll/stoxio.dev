package com.lamprism.stoxio.server.web.controller.schedule.model

import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.agent.schedule.TaskAction
import com.lamprism.stoxio.agent.schedule.TaskTrigger
import java.time.Instant
import com.lamprism.stoxio.agent.schedule.ScheduledTaskView as DomainScheduledTaskView

/**
 * A scheduled task as returned to the client. Thin mapping over the domain
 * [com.lamprism.stoxio.agent.schedule.ScheduledTaskView]; the id is the task's stable id.
 *
 * @author RollW
 */
data class ScheduledTaskView(
    val id: String,
    val title: String,
    val enabled: Boolean,
    val trigger: TaskTrigger,
    val action: TaskAction,
    val delivery: DeliverySpec,
    val conversationId: String?,
    val lastRun: ScheduledTaskRunView?,
    val status: ScheduledTaskStatus,
    val nextFireAt: Instant?,
    val lastFiredAt: Instant?,
    val runCount: Int,
    val maxRuns: Int?,
    val expiresAt: Instant?,
) {
    companion object {
        @JvmStatic
        fun from(view: DomainScheduledTaskView): ScheduledTaskView = ScheduledTaskView(
            id = view.id,
            title = view.title,
            enabled = view.enabled,
            trigger = view.trigger,
            action = view.action,
            delivery = view.delivery,
            conversationId = view.conversationId ?: view.lastRun?.conversationId,
            lastRun = view.lastRun?.let { ScheduledTaskRunView.from(it) },
            status = view.status,
            nextFireAt = view.nextFireAt,
            lastFiredAt = view.lastFiredAt,
            runCount = view.runCount,
            maxRuns = view.maxRuns,
            expiresAt = view.expiresAt,
        )
    }
}
