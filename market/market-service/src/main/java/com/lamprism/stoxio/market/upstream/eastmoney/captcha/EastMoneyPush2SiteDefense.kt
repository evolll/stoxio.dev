package com.lamprism.stoxio.market.upstream.eastmoney.captcha

import com.lamprism.stoxio.network.defense.SiteDefense
import com.lamprism.stoxio.network.defense.SiteDefensePreflightResult
import com.lamprism.stoxio.network.defense.SiteDefenseUnblockResult
import org.springframework.stereotype.Component

/**
 * Dedicated defense for the push2/push2his quote family.
 *
 * This is the only EastMoney path whose Titan slider unblock flow has live verification. Other
 * EastMoney subdomains use their own defenses rather than sharing this one implicitly.
 *
 * @author RollW
 */
@Component
class EastMoneyPush2SiteDefense(
    private val solver: EastMoneyCaptchaSolver,
    private val cookieIdentity: EastMoneyCookieIdentity,
) : SiteDefense {

    override fun supports(host: String): Boolean =
        host == PUSH2_HOST || host == PUSH2HIS_HOST ||
                host.endsWith(".$PUSH2_HOST") || host.endsWith(".$PUSH2HIS_HOST")

    override fun supportsSource(sourceName: String): Boolean =
        sourceName == PRICE_SOURCE ||
                sourceName == FOREX_SOURCE ||
                sourceName == FUND_EXCHANGE_SOURCE ||
                sourceName.startsWith(BOARD_SOURCE_PREFIX)

    override fun priority(): Int = PUSH2_PRIORITY

    override fun cooldownMillis(): Long = PUSH2_COOLDOWN_MILLIS

    override fun warmupUrls(): List<String> = listOf("https://quote.eastmoney.com/")

    override fun preflight(channelId: String, host: String): SiteDefensePreflightResult {
        cookieIdentity.ensureInitialized(channelId)
        return if (solver.isBlocked(channelId)) {
            SiteDefensePreflightResult.BLOCKED
        } else {
            SiteDefensePreflightResult.READY
        }
    }

    override fun isBlocked(channelId: String, host: String): Boolean =
        solver.isBlocked(channelId)

    override fun unblock(channelId: String, host: String): SiteDefenseUnblockResult {
        if (!solver.isBlocked(channelId)) {
            return SiteDefenseUnblockResult.NOT_BLOCKED
        }
        if (!solver.solve(channelId)) {
            return SiteDefenseUnblockResult.FAILED
        }
        cookieIdentity.markCheckUserOk(channelId)
        return SiteDefenseUnblockResult.PASSED
    }

    companion object {
        private const val PUSH2_HOST = "push2.eastmoney.com"
        private const val PUSH2HIS_HOST = "push2his.eastmoney.com"
        private const val PRICE_SOURCE = "eastmoney"
        private const val FOREX_SOURCE = "eastmoney-forex"
        private const val FUND_EXCHANGE_SOURCE = "eastmoney-fund-exchange-quote"
        private const val BOARD_SOURCE_PREFIX = "eastmoney-board"
        private const val PUSH2_PRIORITY = 10
        private const val PUSH2_COOLDOWN_MILLIS = 10 * 60 * 1000L
    }
}
