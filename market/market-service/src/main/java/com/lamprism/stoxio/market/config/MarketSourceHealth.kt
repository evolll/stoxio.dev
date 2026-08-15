package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthStatus
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.Duration

/**
 * Provides market-scoped access to shared source health state.
 *
 * @author RollW
 */
interface MarketSourceHealth {

    fun tryAcquire(sourceName: String): SourceRequestPermit?

    fun recordSuccess(permit: SourceRequestPermit)

    fun recordFailure(
        permit: SourceRequestPermit,
        failureKind: SourceFailureKind = SourceFailureKind.TRANSIENT,
        retryAfter: Duration? = null,
    )

    fun isHealthy(sourceName: String): Boolean

    fun recordSuccess(sourceName: String)

    fun recordSuccess(sourceName: String, channelId: String)

    fun recordFailure(
        sourceName: String,
        failureKind: SourceFailureKind = SourceFailureKind.TRANSIENT,
        retryAfter: Duration? = null,
    )

    fun status(sourceName: String): SourceHealthStatus
}
