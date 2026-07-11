package com.lamprism.stoxio.network.http

import com.lamprism.stoxio.network.http.ExternalUrlTarget

/**
 * Executes an action with one validated external address set pinned for DNS resolution.
 *
 * @author RollW
 */
interface PinnedDnsRouting {

    fun <T> withPinnedTarget(target: ExternalUrlTarget, action: () -> T): T
}
