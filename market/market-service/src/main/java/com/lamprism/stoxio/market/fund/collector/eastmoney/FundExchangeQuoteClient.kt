package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyClient
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyConstants
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Fetches on-exchange fund prices through EastMoney push2.
 *
 * @author RollW
 */
@Service
class FundExchangeQuoteClient(
    private val client: EastMoneyClient,
    private val objectMapper: ObjectMapper,
) {

    fun getQuote(code: String, context: SourceRequestContext? = null): ByteArray? {
        for (prefix in marketPrefixes(code)) {
            val body = runCatching {
                client.getQuote("$prefix.$code", EastMoneyConstants.QUOTE_FIELDS, context).body
            }.getOrNull()
            if (hasData(body)) {
                return body
            }
        }
        return null
    }

    private fun hasData(body: ByteArray?): Boolean {
        if (body == null || body.isEmpty()) {
            return false
        }
        val data = runCatching { objectMapper.readTree(body).path("data") }.getOrNull()
            ?: return false
        return !data.isMissingNode && !data.isNull
    }

    private fun marketPrefixes(code: String): List<String> {
        if (code.startsWith(SHANGHAI_LISTED_FUND_PREFIX)) {
            return SHANGHAI_FIRST
        }
        if (code.startsWith(SHENZHEN_LISTED_FUND_PREFIX) || code.startsWith(SHENZHEN_OTC_STYLE_PREFIX)) {
            return SHENZHEN_FIRST
        }
        return SHANGHAI_FIRST
    }

    companion object {
        private const val SHANGHAI_LISTED_FUND_PREFIX = "5"
        private const val SHENZHEN_LISTED_FUND_PREFIX = "1"
        private const val SHENZHEN_OTC_STYLE_PREFIX = "0"

        private val SHANGHAI_FIRST = listOf(
            EastMoneyConstants.SHANGHAI_PREFIX,
            EastMoneyConstants.SHENZHEN_PREFIX,
        )
        private val SHENZHEN_FIRST = listOf(
            EastMoneyConstants.SHENZHEN_PREFIX,
            EastMoneyConstants.SHANGHAI_PREFIX,
        )
    }
}
