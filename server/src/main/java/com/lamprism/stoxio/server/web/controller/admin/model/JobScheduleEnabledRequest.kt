package com.lamprism.stoxio.server.web.controller.admin.model

/**
 * Request to enable or disable a job schedule.
 *
 * @author RollW
 */
data class JobScheduleEnabledRequest(
    val enabled: Boolean,
)
