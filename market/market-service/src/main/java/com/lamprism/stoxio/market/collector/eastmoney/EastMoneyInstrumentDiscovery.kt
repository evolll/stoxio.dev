package com.lamprism.stoxio.market.collector.eastmoney

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentDiscovery
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundCatalog
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Discovers instruments from EastMoney's search suggest API (searchapi.eastmoney.com).
 * This is the same API used by AKShare and EastMoney's web search box — it returns matching
 * instruments by code, name, or pinyin without fetching the entire catalog upfront.
 *
 * @author RollW
 */
@Service
class EastMoneyInstrumentDiscovery(
    private val client: EastMoneyDiscoveryClient,
    private val objectMapper: ObjectMapper,
    private val fundCatalog: EastMoneyFundCatalog,
) : InstrumentDiscovery {

    override fun search(keyword: String, type: InstrumentType?, offset: Int, limit: Int): List<Instrument> {
        if (limit <= 0 || offset < 0) {
            return emptyList()
        }
        // Upstream paginates only by total count, so fetch the whole prefix up to the window end and
        // slice locally. Type filtering happens after parsing, so over-fetch a margin to keep the
        // window full once a type filter drops some rows.
        val fetchCount = (offset + limit).let { if (type == null) it else it * TYPE_FILTER_MARGIN }
        val body = runCatching {
            client.search(keyword, fetchCount)
        }.getOrElse { cause ->
            logger.warn("EastMoney search failed for keyword '{}'", keyword, cause)
            return emptyList()
        }
        val all = parseResults(body, type)
        if (offset >= all.size) {
            return emptyList()
        }
        return all.subList(offset, minOf(offset + limit, all.size)).toList()
    }

    private fun parseResults(body: String, filterType: InstrumentType?): List<Instrument> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val data = root.path("QuotationCodeTable").path("Data")
        if (!data.isArray) {
            return emptyList()
        }
        return data.mapNotNull { node -> parseInstrument(node) }
            .filter { it.name.isNotEmpty() }
            .filter { filterType == null || it.type == filterType }
    }

    private fun parseInstrument(node: JsonNode): Instrument? {
        val code = node.path("Code").asString("").ifEmpty { return null }
        val name = node.path("Name").asString("").ifEmpty { return null }
        val mktNum = node.path("MktNum").asString("")
        val type = resolveType(code, mktNum, node.path("Classify").asString(""))
        return Instrument(code = code, name = name, type = type)
    }

    /**
     * Resolves the instrument type, consulting the authoritative fund catalog first so an open-ended
     * fund is never misread as a stock when the suggest API omits a usable Classify. Everything else
     * defers to the static market-number and classify mapping.
     */
    private fun resolveType(code: String, mktNum: String, classify: String): InstrumentType {
        if (fundCatalog.isFund(code)) {
            return InstrumentType.FUND
        }
        return resolveType(mktNum, classify)
    }

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyInstrumentDiscovery::class.java)

        /**
         * Multiplier applied to the requested count when a type filter is set, so the window stays
         * full after type-filtered rows are dropped from the upstream batch.
         */
        private const val TYPE_FILTER_MARGIN = 3

        /**
         * Maps EastMoney market number + classify to InstrumentType.
         * MktNum: 1/100=SH, 0/2/200=SZ, 105=NASDAQ, 106=NYSE, 107=AMEX, 116/128=HK
         */
        private fun resolveType(mktNum: String, classify: String): InstrumentType = when {
            classify.equals("UsStock", ignoreCase = true) -> InstrumentType.STOCK_US
            classify.equals("HKStock", ignoreCase = true) -> InstrumentType.STOCK_HK
            classify.equals("AStock", ignoreCase = true) -> InstrumentType.STOCK_CN
            classify.equals("Fund", ignoreCase = true) -> InstrumentType.FUND
            classify.equals("OTCFUND", ignoreCase = true) -> InstrumentType.FUND
            classify.equals("ETF", ignoreCase = true) -> InstrumentType.ETF
            classify.equals("Index", ignoreCase = true) -> InstrumentType.INDEX
            classify.equals("Bond", ignoreCase = true) -> InstrumentType.BOND
            classify.equals("Futures", ignoreCase = true) -> InstrumentType.FUTURES
            classify.equals("SGE", ignoreCase = true) -> InstrumentType.FUTURES
            // 150 is EastMoney's market number for off-exchange (OTC) open-ended funds; tag it FUND
            // even when Classify is blank, the gap that let funds fall through to the stock default.
            mktNum == "150" -> InstrumentType.FUND
            mktNum == "113" -> InstrumentType.FUTURES
            mktNum == "114" -> InstrumentType.FUTURES_GLOBAL
            mktNum == "118" -> InstrumentType.FUTURES
            mktNum in listOf("105", "106", "107") -> InstrumentType.STOCK_US
            mktNum in listOf("116", "128") -> InstrumentType.STOCK_HK
            mktNum in listOf("1", "100", "0", "2", "200") -> InstrumentType.STOCK_CN
            else -> InstrumentType.STOCK_CN
        }
    }
}
