package com.lamprism.stoxio.network.throttle

import com.lamprism.stoxio.network.health.SourceHealthKey
import java.time.Duration

/**
 * Controls the minimum interval between requests sent to one source.
 *
 * @author RollW
 */
interface SourceRequestGate {

    fun tryAcquire(key: SourceHealthKey, minimumInterval: Duration): Boolean
}
