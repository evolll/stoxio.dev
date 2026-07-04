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
import com.lamprism.stoxio.market.candle.DailyChange
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.market.profile.InstrumentProfileResolver
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import java.time.LocalDate
import kotlin.math.round
import org.springframework.stereotype.Component

/**
 * @author RollW
 */
@Component
class MarketAdvisorTool(
    private val marketQuery: MarketQuery,
    private val instrumentRegistry: InstrumentRegistry,
    private val instrumentProfileResolver: InstrumentProfileResolver,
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
    ): ToolCallResult<QuoteBrief> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val quote = runCatching { marketQuery.quote(instrument) }.getOrNull()
        val brief = quote?.let {
            val name = instrumentRegistry.register(instrument)?.name ?: instrument.code
            QuoteBrief(it.instrumentId, name, it.last.toCompactString(), round2(it.changePercent))
        } ?: QuoteBrief(instrument.code, instrument.code, "N/A", 0.0)
        return ToolCallResult.ok(brief)
    }

    @Tool(
        name = "market_get_daily_closes",
        value = [
            "Get up to n recent daily closing prices for one instrument, oldest first. n is capped at 30.",
        ],
    )
    fun getDailyCloses(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
        @P(name = "n", description = "Number of recent trading days to return, max 30") n: Int,
    ): ToolCallResult<List<DailyClose>> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val limit = ToolArguments.coerceLimit(n, 30)
        val candles = recentDailyCandles(instrument, limit)
        return ToolCallResult.ok(candles.map { DailyClose(it.date.toString(), it.close.toCompactString()) })
    }

    @Tool(
        name = "market_get_gain_loss_calendar",
        value = [
            "Get a daily gain/loss calendar for the last n trading days of one instrument, oldest first. n is capped at 120. Returns date and change percent per day.",
        ],
    )
    fun getGainLossCalendar(
        @P(
            name = "instrumentId",
            description = "Instrument canonical id, e.g. 'STOCK.CN.600519' or 'STOCK.US.AAPL'",
        ) instrumentId: String,
        @P(name = "n", description = "Number of recent trading days, max 120") n: Int,
    ): ToolCallResult<List<CalendarDay>> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val limit = ToolArguments.coerceLimit(n, 120)
        val calendar = recentDailyChanges(instrument, limit)
            .map { CalendarDay(it.date.toString(), round2(it.changePercent)) }
        return ToolCallResult.ok(calendar)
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
    ): ToolCallResult<String> {
        val resolution = ToolArguments.requireInstrument(instrumentId)
        val instrument = resolution.instrumentId
            ?: return ToolCallResult.fail(resolution.error.orEmpty())
        val localDate = ToolArguments.requireDate(date)
            ?: return ToolCallResult.fail("Invalid date '$date'. Expected format ${ToolArguments.dateFormat()}.")
        val price = runCatching { marketQuery.quote(instrument, localDate).last.amount }.getOrNull()
            ?: return ToolCallResult.fail("No price for ${instrument.code} on $date.")
        return ToolCallResult.ok(price.toPlainString())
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

    private fun recentDailyCandles(instrument: InstrumentId, limit: Int): List<Candle> {
        val endDate = LocalDate.now()
        val startDate = endDate.minusDays(calendarSpanFor(limit))
        return runCatching {
            marketQuery.candles(
                instrument,
                CandlePeriod.DAILY,
                startDate,
                endDate,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            )
        }.getOrDefault(emptyList()).takeLast(limit)
    }

    private fun recentDailyChanges(instrument: InstrumentId, limit: Int): List<DailyChange> {
        val candles = recentDailyCandles(instrument, limit + 1)
        return toDailyChanges(candles).takeLast(limit)
    }

    private fun toDailyChanges(candles: List<Candle>): List<DailyChange> =
        candles.mapIndexed { index, candle ->
            val previousClose = if (index > 0) {
                candles[index - 1].close.amount.toDouble()
            } else {
                0.0
            }
            val close = candle.close.amount.toDouble()
            val changePercent = if (previousClose != 0.0) {
                (close - previousClose) / previousClose * 100
            } else {
                0.0
            }
            DailyChange(candle.date, candle.close, changePercent)
        }

    private fun calendarSpanFor(limit: Int): Long {
        val safeLimit = limit.coerceAtLeast(1).toLong()
        return safeLimit * CALENDAR_DAYS_PER_TRADING_WEEK / TRADING_DAYS_PER_WEEK + BASELINE_LOOKBACK_DAYS
    }

    private fun round2(value: Double): Double = round(value * 100.0) / 100.0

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
        private const val BASELINE_LOOKBACK_DAYS = 14L
        private const val CALENDAR_DAYS_PER_TRADING_WEEK = 7L
        private const val TRADING_DAYS_PER_WEEK = 5L
    }
}
