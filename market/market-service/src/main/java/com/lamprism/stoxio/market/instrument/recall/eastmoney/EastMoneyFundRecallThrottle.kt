package com.lamprism.stoxio.market.instrument.recall.eastmoney

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Component

/**
 * Shared request pacing for EastMoney fund recall endpoints.
 *
 * @author RollW
 */
@Component
class EastMoneyFundRecallThrottle {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun <T> execute(request: () -> T): T = rateLimiter.throttled(request)

    companion object {
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 500L
    }
}
