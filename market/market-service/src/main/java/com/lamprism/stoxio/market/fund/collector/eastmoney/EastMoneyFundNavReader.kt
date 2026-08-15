package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.nav.FundNavReader
import com.lamprism.stoxio.market.fund.nav.FundNavSnapshot
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Fund NAV reader backed by EastMoney's fund endpoints.
 *
 * @author RollW
 */
@Service
class EastMoneyFundNavReader(
    private val client: EastMoneyFundClient,
    objectMapper: ObjectMapper,
) : FundNavReader {

    private val parser = EastMoneyFundParser(objectMapper)

    override fun latest(id: InstrumentId): FundNavSnapshot? {
        val fundCode = id.code
        // The desktop fund page sources from pingzhongdata and no longer calls fundgz, so history
        // is primary; the estimate endpoint remains only as a fallback for intraday estimates.
        val history = runCatching {
            parser.parseLatestNav(fundCode, client.getNavHistory(fundCode))
        }.getOrNull()
        if (history != null) {
            return history
        }
        val estimate = runCatching { parser.parseNav(fundCode, client.getEstimate(fundCode)) }
            .getOrNull()
        if (estimate != null) {
            return estimate
        }
        val body = runCatching { client.getDailyNav(fundCode, DAILY_NAV_ROWS) }.getOrNull()
            ?: return null
        val dailyNav = parser.parseDailyNav(body) ?: return null
        return FundNavSnapshot(
            name = fundCode,
            nav = dailyNav.nav,
            estimatedNav = null,
            estimatedChangePercent = null,
            navDate = dailyNav.navDate,
        )
    }

    private companion object {
        private const val DAILY_NAV_ROWS = 1
    }
}
