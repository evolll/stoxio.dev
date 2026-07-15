package com.lamprism.stoxio.agent.tools.market

import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolCallResult
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.facts.InstrumentFactsQuery
import com.lamprism.stoxio.market.facts.InstrumentFactsSnapshot
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.market.profile.InstrumentProfileResolver
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.technical.TechnicalAnalysisQuery
import com.lamprism.stoxio.market.technical.TechnicalAnalysisSnapshot
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class MarketAdvisorTool(
    private val marketQuery: MarketQuery,
    private val instrumentRegistry: InstrumentRegistry,
    private val instrumentProfileResolver: InstrumentProfileResolver,
    private val technicalAnalysisQuery: TechnicalAnalysisQuery,
    private val instrumentFactsQuery: InstrumentFactsQuery,
) : HeadlessAdvisorTool {

    @Tool(
        name = "market_resolve_instrument",
        value = [
            "Resolve a free-text query (name or code) to candidate instruments with optional type and region filters. Returns up to a page of matches; pass a higher offset to page through more candidates when the first page does not contain the intended instrument.",
        ],
    )
    fun resolveInstrument(
        @P(name = "query", description = "Free text query: stock name, ticker code, or keyword") query: String,
        @P(
            name = "type",
            description = "Optional instrument type filter: STOCK, FUND, ETF, INDEX, BOND, FUTURES, CURRENCY, or CRYPTO. Use an empty string when unknown.",
            defaultValue = "",
        ) type: String,
        @P(
            name = "region",
            description = "Optional market region filter: CN, US, HK, or GLOBAL. Use an empty string when unknown.",
            defaultValue = "",
        ) region: String,
        @P(
            name = "offset",
            description = "Number of leading matches to skip for paging, 0 for the first page",
            defaultValue = "0",
        ) offset: Int,
    ): ToolCallResult<List<InstrumentMatch>> {
        if (query.isBlank()) {
            return ToolCallResult.fail("query is required and must not be blank.")
        }
        val resolvedType = parseType(type)
        if (type.isNotBlank() && resolvedType == null) {
            return ToolCallResult.fail("Invalid type '$type'. Expected one of STOCK, FUND, ETF, INDEX, BOND, FUTURES, CURRENCY, CRYPTO, or empty.")
        }
        val resolvedRegion = parseRegion(region)
        if (region.isNotBlank() && resolvedRegion == null) {
            return ToolCallResult.fail("Invalid region '$region'. Expected one of CN, US, HK, GLOBAL, or empty.")
        }
        val safeOffset = offset.coerceAtLeast(0)
        val matches = marketQuery.searchInstruments(
            query.trim(),
            resolvedType,
            resolvedRegion,
            safeOffset,
            RESOLVE_LIMIT,
        ).map {
            InstrumentMatch(
                id = it.id,
                type = it.type.name,
                region = it.region.name,
                name = it.name,
            )
        }
        return ToolCallResult.ok(matches)
    }

    @Tool(
        name = "market_get_quote",
        value = [
            "Get the latest price snapshot for one instrument. Returns instrument id, name, last price, and day change percent.",
        ],
    )
    fun getQuote(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
    ): ToolCallResult<QuoteSnapshot> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val quote = runCatching { marketQuery.quote(instrument) }.getOrNull()
            ?: return ToolCallResult.fail("Latest quote is unavailable for ${instrument.canonical}.")
        val snapshot = quote.let {
            val name = instrumentRegistry.register(instrument)?.name ?: instrument.code
            QuoteSnapshot(it.instrumentId, name, it.last.toCompactString(), it.changePercent, it.timestamp.toString())
        }
        return ToolCallResult.ok(snapshot)
    }

    @Tool(
        name = "market_get_technical_analysis",
        value = [
            "Get versioned daily technical indicators for one stock, ETF, or off-exchange fund: MA and EMA (5, 10, 20, 60), MACD (12, 26, 9), Wilder RSI (6, 14, 24), KDJ (9, 3, 3) when OHLC ranges are meaningful, and Bollinger Bands (20, 2). Returns as-of date, adjustment basis, availability status, and an explicit warning when data is unavailable or insufficient.",
        ],
    )
    fun getTechnicalAnalysis(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
    ): ToolCallResult<TechnicalAnalysisSnapshot> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        return ToolCallResult.ok(technicalAnalysisQuery.latest(instrument))
    }

    @Tool(
        name = "market_get_instrument_facts",
        value = [
            "Get available valuation, financial report, and fund subscription facts for one instrument. Returns typed facts with source, event time, availability status, original-currency money values, and an explicit warning when no facts are available. reportCount selects the latest distinct financial report periods from 1 to 8.",
        ],
    )
    fun getInstrumentFacts(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519', 'STOCK.US.AAPL', or 'FUND.CN.161226'",
        ) instrumentId: String,
        @P(
            name = "reportCount",
            description = "Number of latest distinct financial report periods to return, from 1 to 8",
            defaultValue = "1",
        ) reportCount: Int,
    ): ToolCallResult<InstrumentFactsSnapshot> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        return ToolCallResult.ok(instrumentFactsQuery.facts(instrument, reportCount))
    }

    @Tool(
        name = "market_get_price_range",
        value = [
            "Get a compact daily price-range summary for one instrument over an explicit date interval. Returns first and last close, highest and lowest close with dates, trading-day count, and total return. Use market_get_close_on_date when a specific close is required.",
        ],
    )
    fun getPriceRange(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
        @P(name = "startDate", description = "Inclusive start date in yyyy-MM-dd format") startDate: String,
        @P(name = "endDate", description = "Inclusive end date in yyyy-MM-dd format") endDate: String,
    ): ToolCallResult<PriceRange> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val start = ToolArguments.requireDate(startDate)
            ?: return ToolCallResult.fail("Invalid startDate '$startDate'. Expected format ${ToolArguments.dateFormat()}.")
        val end = ToolArguments.requireDate(endDate)
            ?: return ToolCallResult.fail("Invalid endDate '$endDate'. Expected format ${ToolArguments.dateFormat()}.")
        if (end.isBefore(start)) {
            return ToolCallResult.fail("endDate must be on or after startDate.")
        }
        if (end.isAfter(start.plusDays(MAX_PRICE_RANGE_DAYS))) {
            return ToolCallResult.fail("The requested price range must not exceed $MAX_PRICE_RANGE_DAYS calendar days.")
        }
        val candles = runCatching {
            marketQuery.candles(
                instrument,
                CandlePeriod.DAILY,
                start,
                end,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            )
        }.getOrNull()?.sortedBy(Candle::date).orEmpty()
        if (candles.isEmpty()) {
            return ToolCallResult.fail("No adjusted daily candles are available for ${instrument.canonical} from $startDate to $endDate.")
        }
        return ToolCallResult.ok(PriceRange.from(instrument.canonical, candles))
    }

    @Tool(
        name = "market_get_close_on_date",
        value = [
            "Get the closing price for one instrument on a specific date (yyyy-MM-dd). Returns an error when the date is malformed or no data exists.",
        ],
    )
    fun getCloseOnDate(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
        @P(name = "date", description = "Date in yyyy-MM-dd format") date: String,
    ): ToolCallResult<HistoricalClose> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val localDate = ToolArguments.requireDate(date)
            ?: return ToolCallResult.fail("Invalid date '$date'. Expected format ${ToolArguments.dateFormat()}.")
        val price = runCatching { marketQuery.quote(instrument, localDate).last }.getOrNull()
            ?: return ToolCallResult.fail("No price for ${instrument.code} on $date.")
        return ToolCallResult.ok(HistoricalClose(instrument.canonical, localDate.toString(), price.toCompactString()))
    }

    @Tool(
        name = "market_get_instrument_profile",
        value = [
            "Get an instrument profile. Leave date empty to get the latest stored profile. Use TRADE_CONSTRAINTS before assessing or recording fund trades, and FEE_SCHEDULE when fees matter.",
        ],
    )
    fun getInstrumentProfile(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'FUND.CN.161226' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
        @P(
            name = "profileType",
            description = "Profile type: TRADE_CONSTRAINTS, FEE_SCHEDULE, or CONTRACT_SPEC",
        ) profileType: String,
        @P(
            name = "date",
            description = "Effective date in yyyy-MM-dd format. Leave empty to use the latest stored profile.",
            defaultValue = "",
        ) date: String,
    ): ToolCallResult<InstrumentProfileBrief> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val type = parseProfileType(profileType)
            ?: return ToolCallResult.fail(
                "Invalid profileType '$profileType'. Expected TRADE_CONSTRAINTS, FEE_SCHEDULE, or CONTRACT_SPEC.",
            )
        val effectiveDate = if (date.isBlank()) {
            null
        } else {
            ToolArguments.requireDate(date)
                ?: return ToolCallResult.fail("Invalid date '$date'. Expected format ${ToolArguments.dateFormat()} or empty.")
        }
        val profile = if (effectiveDate == null) {
            instrumentProfileResolver.resolveLatest(instrument, type)
        } else {
            instrumentProfileResolver.resolveEffective(instrument, type, effectiveDate)
        }
            ?: return ToolCallResult.fail(noProfileMessage(instrument.canonical, type, effectiveDate))
        return ToolCallResult.ok(
            InstrumentProfileBrief(
                instrumentId = profile.instrumentId.canonical,
                profileType = profile.type.name,
                effectiveDate = profile.effectiveDate.toString(),
                payload = profile.payload,
            ),
        )
    }

    private fun parseType(value: String): InstrumentType? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return runCatching { InstrumentType.valueOf(trimmed.uppercase()) }.getOrNull()
    }

    private fun parseRegion(value: String): Region? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return runCatching { Region.valueOf(trimmed.uppercase()) }.getOrNull()
    }

    private fun parseProfileType(value: String): InstrumentProfileType? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        return runCatching { InstrumentProfileType.valueOf(trimmed.uppercase()) }.getOrNull()
    }

    private fun noProfileMessage(
        instrumentId: String,
        type: InstrumentProfileType,
        effectiveDate: LocalDate?,
    ): String {
        if (effectiveDate == null) {
            return "No latest ${type.name} profile for $instrumentId."
        }
        return "No ${type.name} profile for $instrumentId effective on $effectiveDate."
    }

    companion object {
        private const val RESOLVE_LIMIT = 5
        private const val MAX_PRICE_RANGE_DAYS = 366L
    }
}
