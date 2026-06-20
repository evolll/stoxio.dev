package com.lamprism.stoxio.server.web.controller.schedule.model

/**
 * Body for toggling a task's enabled state.
 *
 * @author RollW
 */
data class ScheduledTaskEnabledRequest(
    val enabled: Boolean,
)
