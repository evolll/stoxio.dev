package com.lamprism.stoxio.agent.schedule

import java.time.Instant

/**
 * Parameters to create a scheduled task. The [trigger] / [action] pair are the two axes; the rest are
 * optional guardrails and delivery config.
 *
 * @author RollW
 */
data class CreateScheduledTaskCommand(
    val userId: Long,
    val title: String,
    val trigger: TaskTrigger,
    val action: TaskAction,
    val delivery: DeliverySpec = DeliverySpec(),
    val maxRuns: Int? = null,
    val expiresAt: Instant? = null,
    val enabled: Boolean = true,
)
