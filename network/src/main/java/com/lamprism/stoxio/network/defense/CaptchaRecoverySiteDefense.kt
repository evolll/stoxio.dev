package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.http.ExternalHttpCookieStoreProvider
import java.net.URI

/**
 * Active recovery for sites that present CAPTCHA or challenge pages without a known solver.
 *
 * Recovery drops the host session on the failed channel, warms a landing page to build a fresh
 * identity, and only then reports success. No captcha is solved.
 *
 * @author RollW
 */
class CaptchaRecoverySiteDefense(
    private val channelBoundHttpSupport: ChannelBoundHttpClient,
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
    hostPatterns: List<String>,
    private val sourceMarkers: List<String>,
    private val warmupUrls: List<String>,
    private val defensePriority: Int = SiteDefense.DEFAULT_PRIORITY,
    private val defenseCooldownMillis: Long = SiteDefense.DEFAULT_COOLDOWN_MILLIS,
) : SiteDefense {

    private val hostRoute = DefenseRoute(hostPatterns, emptyList())

    override fun supports(host: String): Boolean =
        hostRoute.matches(host)

    override fun supportsSource(sourceName: String): Boolean =
        sourceMarkers.any { marker -> sourceName.contains(marker, ignoreCase = true) }

    override fun priority(): Int = defensePriority

    override fun cooldownMillis(): Long = defenseCooldownMillis

    override fun unblock(channelId: String, host: String): SiteDefenseUnblockResult {
        cookieStoreProvider.removeCookies(channelId, host)
        val recovered = warmupUrls.any { url ->
            runCatching {
                val response = channelBoundHttpSupport.get(channelId, URI.create(url))
                response.statusCode in RECOVERED_STATUS_RANGE
            }.getOrDefault(false)
        }
        return if (recovered) {
            SiteDefenseUnblockResult.PASSED
        } else {
            SiteDefenseUnblockResult.FAILED
        }
    }

    companion object {
        private val RECOVERED_STATUS_RANGE = 200..399
    }
}
