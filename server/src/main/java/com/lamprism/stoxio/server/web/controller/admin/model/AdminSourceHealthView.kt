package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthEntry
import com.lamprism.stoxio.network.health.SourceHealthState
import java.time.Instant

/**
 * Admin view for one tracked source health record.
 *
 * @author RollW
 */
data class AdminSourceHealthView(
    val scope: String,
    val name: String,
    val channelId: String?,
    val state: SourceHealthState,
    val consecutiveFailures: Int,
    val lastFailureKind: SourceFailureKind?,
    val suspendedUntil: Instant?,
) {

    companion object {

        @JvmStatic
        fun from(entry: SourceHealthEntry): AdminSourceHealthView =
            AdminSourceHealthView(
                entry.key.scope,
                entry.key.name,
                entry.key.channelId,
                entry.status.state,
                entry.status.consecutiveFailures,
                entry.status.lastFailureKind,
                entry.status.suspendedUntil,
            )
    }
}
