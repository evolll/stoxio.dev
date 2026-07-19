package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthKey
import com.lamprism.stoxio.network.health.SourceHealthMonitor
import com.lamprism.stoxio.network.health.SourceHealthStatus
import com.lamprism.stoxio.network.health.SourceHealthState
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.health.SourceRequestContextHolder
import com.lamprism.stoxio.network.health.SourceRequestPermit
import com.lamprism.stoxio.network.http.ExternalHttpChannelRegistry
import org.springframework.stereotype.Component

/**
 * Maps market source names to the shared market health scope.
 *
 * @author RollW
 */
@Component
class MarketSourceHealthImpl(
    private val monitor: SourceHealthMonitor,
    private val channelRegistry: ExternalHttpChannelRegistry,
    private val contextHolder: SourceRequestContextHolder,
) : MarketSourceHealth {

    override fun tryAcquire(sourceName: String): SourceRequestPermit? {
        for (channel in channelRegistry.selectionOrder()) {
            val key = keyOf(sourceName, channel.id)
            val context = SourceRequestContext.forKey(key)
            val permit = monitor.tryAcquire(key, context) ?: continue
            contextHolder.bind(context)
            return permit
        }
        return null
    }

    override fun recordSuccess(permit: SourceRequestPermit) {
        try {
            monitor.recordSuccess(permit)
        } finally {
            contextHolder.clear()
        }
    }

    override fun recordFailure(permit: SourceRequestPermit, failureKind: SourceFailureKind) {
        try {
            monitor.recordFailure(permit, failureKind)
        } finally {
            contextHolder.clear()
        }
    }

    override fun isHealthy(sourceName: String): Boolean {
        return channelRegistry.selectionOrder().any { channel ->
            monitor.isAvailable(keyOf(sourceName, channel.id))
        }
    }

    override fun recordSuccess(sourceName: String) {
        val channelId = contextHolder.current()?.channelId
        if (channelId != null) {
            recordSuccess(sourceName, channelId)
            return
        }
        for (channel in channelRegistry.selectionOrder()) {
            monitor.recordSuccess(keyOf(sourceName, channel.id))
        }
    }

    override fun recordSuccess(sourceName: String, channelId: String) {
        monitor.recordSuccess(keyOf(sourceName, channelId))
    }

    override fun recordFailure(sourceName: String, failureKind: SourceFailureKind) {
        val channelId = contextHolder.current()?.channelId
        if (channelId != null) {
            monitor.recordFailure(keyOf(sourceName, channelId), failureKind)
            return
        }
        for (channel in channelRegistry.selectionOrder()) {
            monitor.recordFailure(keyOf(sourceName, channel.id), failureKind)
        }
    }

    override fun status(sourceName: String): SourceHealthStatus {
        val statuses = channelRegistry.selectionOrder()
            .map { channel -> monitor.status(keyOf(sourceName, channel.id)) }
        return statuses.firstOrNull { status -> status.state == SourceHealthState.ACTIVE }
            ?: statuses.firstOrNull()
            ?: SourceHealthStatus(SourceHealthState.ACTIVE, 0, null, null)
    }

    private fun keyOf(sourceName: String, channelId: String): SourceHealthKey =
        SourceHealthKey(MARKET_SCOPE, sourceName, channelId)

    private companion object {
        private const val MARKET_SCOPE = "market"
    }
}
