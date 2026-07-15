package com.lamprism.stoxio.server.service

/**
 * Launches a persisted job schedule without blocking the caller.
 *
 * @author RollW
 */
interface BackgroundJobLauncher {

    fun launch(scheduleId: String): Boolean
}
