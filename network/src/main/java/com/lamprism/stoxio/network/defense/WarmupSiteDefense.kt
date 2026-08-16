package com.lamprism.stoxio.network.defense

/**
 * Default active recovery for sites without a reverse-engineered unblock flow.
 *
 * Recovery is a strict-channel warmup request to the configured landing pages. A successful warmup
 * restores the source health for that channel; no captcha is solved.
 *
 * @author RollW
 */
class WarmupSiteDefense(
    private val channelBoundHttpSupport: ChannelBoundHttpClient,
    hostPatterns: List<String>,
    private val sourceMarkers: List<String>,
    private val warmupUrls: List<String>,
    private val defensePriority: Int = SiteDefense.DEFAULT_PRIORITY,
    private val defenseCooldownMillis: Long = SiteDefense.DEFAULT_COOLDOWN_MILLIS,
) : SiteDefense {

    private val hostRoute = SourceDefensePlan(hostPatterns, emptyList())

    override fun supports(host: String): Boolean =
        hostRoute.matches(host)

    override fun supportsSource(sourceName: String): Boolean =
        sourceMarkers.any { marker -> sourceName.contains(marker, ignoreCase = true) }

    override fun priority(): Int = defensePriority

    override fun cooldownMillis(): Long = defenseCooldownMillis

    override fun warmupUrls(): List<String> = warmupUrls

    override fun unblock(channelId: String, host: String): SiteDefenseUnblockResult =
        if (SiteWarmupRecovery.warmup(channelBoundHttpSupport, channelId, warmupUrls)) {
            SiteDefenseUnblockResult.PASSED
        } else {
            SiteDefenseUnblockResult.FAILED
        }

}
