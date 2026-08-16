package com.lamprism.stoxio.market.quote.collector.yahoo

import com.lamprism.stoxio.network.defense.SiteDefense
import com.lamprism.stoxio.network.defense.SiteDefensePreflightResult
import com.lamprism.stoxio.network.defense.SiteDefenseUnblockResult
import org.springframework.stereotype.Component

/**
 * Yahoo Finance dedicated defense: cookie warmup plus crumb renewal on the failed channel.
 *
 * @author RollW
 */
@Component
class YahooSiteDefense(
    private val crumbProvider: YahooCrumbProvider,
) : SiteDefense {

    override fun supports(host: String): Boolean =
        host.endsWith("yahoo.com")

    override fun supportsSource(sourceName: String): Boolean =
        sourceName.contains("yahoo", ignoreCase = true)

    override fun priority(): Int = YAHOO_PRIORITY

    override fun cooldownMillis(): Long = YAHOO_COOLDOWN_MILLIS

    override fun warmupUrls(): List<String> = listOf("https://finance.yahoo.com/")

    override fun preflight(channelId: String, host: String): SiteDefensePreflightResult {
        return if (crumbProvider.crumb(channelId).isNullOrBlank()) {
            SiteDefensePreflightResult.BLOCKED
        } else {
            SiteDefensePreflightResult.READY
        }
    }

    override fun unblock(channelId: String, host: String): SiteDefenseUnblockResult {
        return if (crumbProvider.refresh(channelId).isNullOrBlank()) {
            SiteDefenseUnblockResult.FAILED
        } else {
            SiteDefenseUnblockResult.PASSED
        }
    }

    companion object {
        private const val YAHOO_PRIORITY = 22
        private const val YAHOO_COOLDOWN_MILLIS = 10 * 60 * 1000L
    }
}
