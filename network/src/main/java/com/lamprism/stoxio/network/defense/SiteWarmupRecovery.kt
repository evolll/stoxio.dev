package com.lamprism.stoxio.network.defense

import java.net.URI

/**
 * Shared warmup request loop used by warmup-based site defenses.
 *
 * @author RollW
 */
object SiteWarmupRecovery {

    /**
     * Requests every configured warmup URL on the pinned channel and reports whether at least one
     * landed with a browser-acceptable status.
     */
    fun warmup(
        channelBoundHttpClient: ChannelBoundHttpClient,
        channelId: String,
        warmupUrls: List<String>,
    ): Boolean =
        warmupUrls.any { url ->
            runCatching {
                val response = channelBoundHttpClient.getStatus(channelId, URI.create(url))
                response.statusCode in RECOVERED_STATUS_RANGE
            }.getOrDefault(false)
        }

    private val RECOVERED_STATUS_RANGE = 200..399
}
