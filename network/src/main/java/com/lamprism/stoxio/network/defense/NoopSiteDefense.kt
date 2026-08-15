package com.lamprism.stoxio.network.defense

/**
 * Stand-in returned when no site-specific defense is registered for a host.
 *
 * @author RollW
 */
object NoopSiteDefense : SiteDefense {

    override fun supports(host: String): Boolean = false

    override fun isBlocked(channelId: String, host: String): Boolean = false
}
