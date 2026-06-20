package com.lamprism.stoxio.server.web.controller.schedule.model

import com.lamprism.stoxio.agent.schedule.TaskAction
import com.lamprism.stoxio.agent.schedule.TaskTrigger
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import java.time.Instant

/**
 * Body for creating or replacing a scheduled task. The polymorphic [trigger] and [action] are
 * accepted as their value-object shapes (Jackson maps the discriminated JSON directly), keeping the
 * wire format the same as what is stored. Guardrails are optional.
 *
 * @author RollW
 */
data class ScheduledTaskRequest(
    @field:NotBlank
    val title: String?,
    @field:NotNull
    val trigger: TaskTrigger?,
    @field:NotNull
    val action: TaskAction?,
    val channels: List<String>? = null,
    val maxRuns: Int? = null,
    val expiresAt: Instant? = null,
    val enabled: Boolean = true,
)
