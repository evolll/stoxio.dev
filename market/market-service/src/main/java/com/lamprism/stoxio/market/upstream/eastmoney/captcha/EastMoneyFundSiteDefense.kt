package com.lamprism.stoxio.market.upstream.eastmoney.captcha

import com.lamprism.stoxio.network.defense.ChannelBoundHttpClient
import com.lamprism.stoxio.network.defense.SiteDefense
import com.lamprism.stoxio.network.defense.SiteDefensePreflightResult
import com.lamprism.stoxio.network.defense.SiteDefenseUnblockResult
import java.net.URI
import org.springframework.stereotype.Component

/**
 * Dedicated defense for the fund.eastmoney.com and fundf10.eastmoney.com family.
 *
 * Two distinct unblock paths are handled:
 * 1. IP blocked: reuse the verified Titan captcha solve on the failed channel.
 * 2. Access denied without an IP block (for example rankhandler ErrCode -999): hard-recover by
 *    warming the ranking page with the required Referer on the failed channel, rebuilding the
 *    fund-site session before the caller retries.
 *
 * @author RollW
 */
@Component
class EastMoneyFundSiteDefense(
    private val solver: EastMoneyCaptchaSolver,
    private val cookieIdentity: EastMoneyCookieIdentity,
    private val channelBoundHttpSupport: ChannelBoundHttpClient,
) : SiteDefense {

    override fun supports(host: String): Boolean =
        host == FUND_HOST || host == FUNDF10_HOST ||
                host.endsWith(".$FUND_HOST") || host.endsWith(".$FUNDF10_HOST")

    override fun supportsSource(sourceName: String): Boolean =
        sourceName.startsWith(FUND_SOURCE_PREFIX) ||
                sourceName.startsWith(FUND_RECALL_SOURCE_PREFIX)

    override fun priority(): Int = FUND_PRIORITY

    override fun cooldownMillis(): Long = FUND_COOLDOWN_MILLIS

    override fun warmupUrls(): List<String> = listOf("https://fund.eastmoney.com/")

    override fun preflight(channelId: String, host: String): SiteDefensePreflightResult {
        cookieIdentity.ensureInitialized(channelId)
        return if (solver.isBlocked(channelId)) {
            SiteDefensePreflightResult.BLOCKED
        } else {
            SiteDefensePreflightResult.READY
        }
    }

    override fun unblock(channelId: String, host: String): SiteDefenseUnblockResult {
        if (solver.isBlocked(channelId)) {
            if (!solver.solve(channelId)) {
                return SiteDefenseUnblockResult.FAILED
            }
            cookieIdentity.markCheckUserOk(channelId)
            return SiteDefenseUnblockResult.PASSED
        }
        return recoverFundSession(channelId)
    }

    private fun recoverFundSession(channelId: String): SiteDefenseUnblockResult {
        val recovered = runCatching {
            val response = channelBoundHttpSupport.getStatus(
                channelId,
                URI.create(FUND_RANKING_PAGE_URL),
                headers = mapOf("Referer" to FUND_RANKING_PAGE_URL),
            )
            response.statusCode in RECOVERED_STATUS_RANGE
        }.getOrDefault(false)
        return if (recovered) {
            SiteDefenseUnblockResult.PASSED
        } else {
            SiteDefenseUnblockResult.FAILED
        }
    }

    companion object {
        private const val FUND_HOST = "fund.eastmoney.com"
        private const val FUNDF10_HOST = "fundf10.eastmoney.com"
        private const val FUND_SOURCE_PREFIX = "eastmoney-fund"
        private const val FUND_RECALL_SOURCE_PREFIX = "instrument-recall:eastmoney-fund"
        private const val FUND_RANKING_PAGE_URL = "https://fund.eastmoney.com/data/fundranking.html"
        private const val FUND_PRIORITY = 12
        private const val FUND_COOLDOWN_MILLIS = 10 * 60 * 1000L
        private val RECOVERED_STATUS_RANGE = 200..399
    }
}
