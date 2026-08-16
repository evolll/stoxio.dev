package com.lamprism.stoxio.network.defense

/**
 * Site-specific countermeasure strategy.
 *
 * Implementations are selected by [SiteDefenseRegistry] and executed only through
 * [DedicatedSiteDefenseStep] or the background [SiteUnblockCoordinator]. They never form a separate
 * request flow.
 *
 * @author RollW
 */
interface SiteDefense {

    /**
     * Whether this strategy applies to the target host.
     */
    fun supports(host: String): Boolean

    /**
     * Whether this strategy applies to a source health name that does not carry a host.
     */
    fun supportsSource(sourceName: String): Boolean = false

    /**
     * Lower values run earlier when multiple strategies match the same source.
     */
    fun priority(): Int = DEFAULT_PRIORITY

    /**
     * Minimum spacing between recovery attempts for this strategy, in milliseconds.
     */
    fun cooldownMillis(): Long = DEFAULT_COOLDOWN_MILLIS

    /**
     * Lightweight request-time check executed on the pinned channel.
     */
    fun preflight(channelId: String, host: String): SiteDefensePreflightResult =
        SiteDefensePreflightResult.READY

    /**
     * Whether the pinned channel is currently blocked for this host.
     */
    fun isBlocked(channelId: String, host: String): Boolean = false

    /**
     * Low-risk landing pages used by [WarmupStep] to rebuild a fresh session identity.
     */
    fun warmupUrls(): List<String> = emptyList()

    /**
     * Runs the site-specific unblock or recovery flow on the pinned channel.
     */
    fun unblock(channelId: String, host: String): SiteDefenseUnblockResult =
        SiteDefenseUnblockResult.NOT_SUPPORTED

    companion object {
        const val DEFAULT_PRIORITY = 100
        const val DEFAULT_COOLDOWN_MILLIS = 5 * 60 * 1000L
    }
}
