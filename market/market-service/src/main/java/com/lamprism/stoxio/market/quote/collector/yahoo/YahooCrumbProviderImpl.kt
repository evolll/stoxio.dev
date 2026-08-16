package com.lamprism.stoxio.market.quote.collector.yahoo

import com.lamprism.stoxio.network.defense.ChannelBoundHttpClient
import java.net.URI
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Default [YahooCrumbProvider].
 *
 * The chart endpoint requires a crumb obtained from query1 after a browser-like session is
 * established. Both requests are pinned to the same strict channel so the crumb stays valid for the
 * requests that follow.
 *
 * @author RollW
 */
@Component
class YahooCrumbProviderImpl(
    private val channelBoundHttpClient: ChannelBoundHttpClient,
    private val clock: Clock,
) : YahooCrumbProvider {

    private val crumbs = ConcurrentHashMap<String, CachedCrumb>()

    override fun crumb(channelId: String?): String? {
        val resolvedChannel = channelId ?: DIRECT_CHANNEL_ID
        val cached = crumbs[resolvedChannel]
        if (cached != null && clock.millis() < cached.expiresAtMillis) {
            return cached.value
        }
        return refresh(resolvedChannel)
    }

    override fun refresh(channelId: String): String? {
        val direct = fetchCrumb(channelId)
        if (!direct.isNullOrBlank()) {
            store(channelId, direct)
            return direct
        }
        warmup(channelId)
        val warmed = fetchCrumb(channelId)
        if (!warmed.isNullOrBlank()) {
            store(channelId, warmed)
        }
        return warmed
    }

    private fun fetchCrumb(channelId: String): String? =
        runCatching {
            val response = channelBoundHttpClient.get(channelId, URI.create(CRUMB_URL))
            if (response.statusCode !in RECOVERED_STATUS_RANGE) {
                null
            } else {
                response.body.trim().takeIf { crumb -> crumb.isNotEmpty() }
            }
        }.getOrNull()

    private fun warmup(channelId: String) {
        runCatching {
            channelBoundHttpClient.getStatus(channelId, URI.create(WARMUP_URL))
        }
    }

    private fun store(channelId: String, value: String) {
        crumbs[channelId] = CachedCrumb(value, clock.millis() + CRUMB_TTL_MILLIS)
    }

    private data class CachedCrumb(
        val value: String,
        val expiresAtMillis: Long,
    )

    companion object {
        private const val DIRECT_CHANNEL_ID = "direct"
        private const val CRUMB_URL = "https://query1.finance.yahoo.com/v1/test/getcrumb"
        private const val WARMUP_URL = "https://finance.yahoo.com"
        private const val CRUMB_TTL_MILLIS = 10 * 60 * 1000L
        private val RECOVERED_STATUS_RANGE = 200..399
    }
}
