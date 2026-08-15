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

    fun supports(host: String): Boolean

    fun supportsSource(sourceName: String): Boolean = false

    fun priority(): Int = DEFAULT_PRIORITY

    fun cooldownMillis(): Long = DEFAULT_COOLDOWN_MILLIS

    fun preflight(channelId: String, host: String): SiteDefensePreflightResult =
        SiteDefensePreflightResult.READY

    fun isBlocked(channelId: String, host: String): Boolean = false

    fun unblock(channelId: String, host: String): SiteDefenseUnblockResult =
        SiteDefenseUnblockResult.NOT_SUPPORTED

    companion object {
        const val DEFAULT_PRIORITY = 100
        const val DEFAULT_COOLDOWN_MILLIS = 5 * 60 * 1000L
    }
}
