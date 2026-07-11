package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthKey
import com.lamprism.stoxio.network.health.SourceHealthMonitor
import com.lamprism.stoxio.network.health.SourceHealthStatus
import com.lamprism.stoxio.network.health.SourceRequestPermit
import org.springframework.stereotype.Component

/**
 * Maps market source names to the shared market health scope.
 *
 * @author RollW
 */
@Component
class MarketSourceHealthImpl(
    private val monitor: SourceHealthMonitor,
) : MarketSourceHealth {

    override fun tryAcquire(sourceName: String): SourceRequestPermit? = monitor.tryAcquire(keyOf(sourceName))

    override fun recordSuccess(permit: SourceRequestPermit) {
        monitor.recordSuccess(permit)
    }

    override fun recordFailure(permit: SourceRequestPermit, failureKind: SourceFailureKind) {
        monitor.recordFailure(permit, failureKind)
    }

    override fun isHealthy(sourceName: String): Boolean = monitor.isAvailable(keyOf(sourceName))

    override fun recordSuccess(sourceName: String) {
        monitor.recordSuccess(keyOf(sourceName))
    }

    override fun recordFailure(sourceName: String, failureKind: SourceFailureKind) {
        monitor.recordFailure(keyOf(sourceName), failureKind)
    }

    override fun status(sourceName: String): SourceHealthStatus = monitor.status(keyOf(sourceName))

    private fun keyOf(sourceName: String): SourceHealthKey = SourceHealthKey(MARKET_SCOPE, sourceName)

    private companion object {
        private const val MARKET_SCOPE = "market"
    }
}
