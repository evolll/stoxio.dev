package com.lamprism.stoxio.market.instrument.discovery.eastmoney

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentDiscovery
import com.lamprism.stoxio.market.instrument.discovery.eastmoney.EastMoneyInstrumentDiscovery.Companion.isUnsupportedClassify
import com.lamprism.stoxio.market.instrument.discovery.eastmoney.EastMoneyInstrumentDiscovery.Companion.usTypeBy
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyDiscoveryClient
import com.lamprism.stoxio.market.upstream.eastmoney.fund.EastMoneyFundCatalog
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
@Service("eastMoneyInstrumentDiscovery")
class EastMoneyInstrumentDiscovery(
    private val client: EastMoneyDiscoveryClient,
    private val objectMapper: ObjectMapper,
    private val fundCatalog: EastMoneyFundCatalog,
) : InstrumentDiscovery {

    override fun search(
        keyword: String,
        type: InstrumentType?,
        region: Region?,
        offset: Int,
        limit: Int,
    ): List<Instrument> {
        if (limit <= 0 || offset < 0) {
            return emptyList()
        }
        // Upstream paginates only by total count, so fetch the whole prefix up to the window end and
        // slice locally. Filtering happens after parsing, so over-fetch a margin to keep the window
        // full once filters drop some rows.
        val hasFilter = type != null || region != null
        val fetchCount = (offset + limit).let { if (hasFilter) it * FILTER_MARGIN else it }
        val body = runCatching {
            client.search(keyword, fetchCount)
        }.getOrElse { cause ->
            logger.warn("EastMoney search failed for keyword '{}'", keyword, cause)
            return emptyList()
        }
        val all = parseResults(body, type, region)
        if (offset >= all.size) {
            return emptyList()
        }
        return all.subList(offset, minOf(offset + limit, all.size)).toList()
    }

    private fun parseResults(
        body: String,
        filterType: InstrumentType?,
        filterRegion: Region?,
    ): List<Instrument> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val data = root.path("QuotationCodeTable").path("Data")
        if (!data.isArray) {
            return emptyList()
        }
        return data.mapNotNull { node -> parseInstrument(node) }
            .filter { it.name.isNotEmpty() }
            .filter { filterType == null || it.type == filterType }
            .filter { filterRegion == null || it.region == filterRegion }
    }

    private fun parseInstrument(node: JsonNode): Instrument? {
        val code = node.path("Code").asString("").ifEmpty { return null }
        val name = node.path("Name").asString("").ifEmpty { return null }
        val mktNum = node.path("MktNum").asString("")
        // A null classification means the row is not a tradable instrument we support (a board "BK", a
        // UK-listed "LSE" line, an unknown market) — drop it rather than guessing it into a stock.
        val classification = resolveClassification(
            code,
            mktNum,
            node.path("Classify").asString(""),
            node.path("TypeUS").asString(""),
        ) ?: return null
        return Instrument(code = code, name = name, type = classification.type, region = classification.region)
    }

    /**
     * Resolves the (asset class, region) for one suggest-API row, or null when the row is not a
     * tradable instrument we support.
     *
     * The per-row [classify] is the authoritative signal and is consulted first, so the three distinct
     * securities the suggest API returns for a colliding bare code (e.g. "000001" is the stock 平安银行,
     * the index 上证指数 and the fund 华夏成长 — each its own row) each resolve to their true type. A
     * [classify] we recognize as unsupported (a board, a foreign listing) yields null so the row is
     * dropped. Only when [classify] gives no answer at all does the fund catalog act as a fallback —
     * its purpose is to rescue an open-ended fund whose [classify] the suggest API left blank, NOT to
     * override an explicit [classify] (doing so previously mis-tagged the stock and index rows of a
     * fund-colliding code as FUND). A blank-classify row then defers to the market-number mapping.
     *
     * [typeUS] sub-classifies a US row, because the suggest API tags every US listing — common stock,
     * ETF and corporate bond alike — with `Classify:UsStock` and only distinguishes them via this
     * field (1=stock, 5=ETF, 6=bond). Without it, an Apple bond ("AAPL26") or a leveraged ETF ("AAPB")
     * is mislabeled a US stock. It is read only for US rows since the same numbers mean something else
     * in other markets (an A-share's TypeUS is 6 yet it is a stock).
     */
    private fun resolveClassification(code: String, mktNum: String, classify: String, typeUS: String): Classification? {
        classifyType(classify, typeUS)?.let { return it }
        if (isUnsupportedClassify(classify)) {
            return null
        }
        if (fundCatalog.isFund(code)) {
            // Open-ended funds are mainland (CN) by construction of the EastMoney fund catalog.
            return Classification(InstrumentType.FUND, Region.CN)
        }
        return mktNumType(mktNum)
    }

    /**
     * An (asset class, region) pair resolved from one suggest-API row.
     */
    private data class Classification(val type: InstrumentType, val region: Region)

    companion object {
        private val logger = LoggerFactory.getLogger(EastMoneyInstrumentDiscovery::class.java)

        /**
         * Multiplier applied to the requested count when a filter is set, so the window stays full
         * after filtered rows are dropped from the upstream batch.
         */
        private const val FILTER_MARGIN = 3

        /**
         * Maps an EastMoney `Classify` token to a supported (type, region), or null when the token
         * gives no usable answer (blank, or a type the static `Classify` set does not name). A null
         * here is not "unsupported" — [isUnsupportedClassify] decides that — it just means defer to the
         * next signal.
         *
         * `UsStock` is sub-classified by [typeUS] because the suggest API lumps every US listing under
         * it; see [usTypeBy].
         */
        private fun classifyType(classify: String, typeUS: String): Classification? = when {
            classify.equals("UsStock", ignoreCase = true) -> Classification(usTypeBy(typeUS), Region.US)
            classify.equals("HKStock", ignoreCase = true) -> Classification(InstrumentType.STOCK, Region.HK)
            classify.equals("AStock", ignoreCase = true) -> Classification(InstrumentType.STOCK, Region.CN)
            classify.equals("Fund", ignoreCase = true) -> Classification(InstrumentType.FUND, Region.CN)
            classify.equals("OTCFUND", ignoreCase = true) -> Classification(InstrumentType.FUND, Region.CN)
            classify.equals("ETF", ignoreCase = true) -> Classification(InstrumentType.ETF, Region.CN)
            classify.equals("Index", ignoreCase = true) -> Classification(InstrumentType.INDEX, Region.CN)
            classify.equals("Bond", ignoreCase = true) -> Classification(InstrumentType.BOND, Region.CN)
            classify.equals("Futures", ignoreCase = true) -> Classification(InstrumentType.FUTURES, Region.CN)
            classify.equals("SGE", ignoreCase = true) -> Classification(InstrumentType.FUTURES, Region.CN)
            else -> null
        }

        /**
         * Sub-classifies a `Classify:UsStock` row by its `TypeUS` discriminator: 5=ETF, 6=bond,
         * everything else (1=common stock, and any unknown) is a plain stock. The ETF and bond still
         * resolve their secid through the discovery API by letter code (see [SecidResolver]), so
         * tagging them precisely keeps quotes working while labeling the row correctly.
         */
        private fun usTypeBy(typeUS: String): InstrumentType = when (typeUS) {
            "5" -> InstrumentType.ETF
            "6" -> InstrumentType.BOND
            else -> InstrumentType.STOCK
        }

        /**
         * `Classify` tokens that name a category we deliberately do not surface as a tradable
         * instrument: a board/sector ("BK", e.g. BK1617 黄金) and foreign listings the platform does
         * not support yet (London-listed "LSE"). Recognizing them explicitly keeps such rows from
         * falling through to a stock default and polluting results as fake entries.
         */
        private fun isUnsupportedClassify(classify: String): Boolean =
            classify.equals("BK", ignoreCase = true) ||
                    classify.equals("LSE", ignoreCase = true)

        /**
         * Falls back to the market number when `Classify` gave no answer. Returns null for an
         * unrecognized market so the row is dropped rather than mislabeled — the previous catch-all is
         * what let boards and foreign rows become fake stocks.
         *
         * MktNum: 1/100=SH, 0/2/200=SZ, 105/106/107=US, 116/128=HK, 150=OTC fund, 113/118=futures,
         * 114=international futures.
         */
        private fun mktNumType(mktNum: String): Classification? = when (mktNum) {
            "150" -> Classification(InstrumentType.FUND, Region.CN)
            "113" -> Classification(InstrumentType.FUTURES, Region.CN)
            "114" -> Classification(InstrumentType.FUTURES, Region.GLOBAL)
            "118" -> Classification(InstrumentType.FUTURES, Region.CN)
            "105", "106", "107" -> Classification(InstrumentType.STOCK, Region.US)
            "116", "128" -> Classification(InstrumentType.STOCK, Region.HK)
            "1", "100", "0", "2", "200" -> Classification(InstrumentType.STOCK, Region.CN)
            else -> null
        }
    }
}
