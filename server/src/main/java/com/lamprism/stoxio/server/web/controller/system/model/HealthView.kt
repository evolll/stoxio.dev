package com.lamprism.stoxio.server.web.controller.system.model

/**
 * Liveness projection returned by the health endpoint: a fixed status and the application name.
 *
 * @author RollW
 */
data class HealthView(
    val status: String,
    val app: String,
)
