package com.lamprism.stoxio.network.health

import org.springframework.stereotype.Component

/**
 * Default [SourceHealthQuery] backed by the shared monitor.
 *
 * @author RollW
 */
@Component
class SourceHealthQueryImpl(
    private val monitor: SourceHealthMonitor,
) : SourceHealthQuery {

    override fun listAll(): List<SourceHealthEntry> =
        monitor.listAll()

    override fun status(scope: String, name: String, channelId: String?): SourceHealthStatus? {
        val entry = monitor.listAll().firstOrNull { candidate ->
            candidate.key.scope == scope &&
                    candidate.key.name == name &&
                    candidate.key.channelId == channelId
        }
        return entry?.status
    }

    override fun reset(scope: String, name: String, channelId: String?) {
        monitor.reset(scope, name, channelId)
    }
}
