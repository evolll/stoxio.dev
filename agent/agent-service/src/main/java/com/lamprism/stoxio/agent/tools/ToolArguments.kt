package com.lamprism.stoxio.agent.tools

import com.lamprism.stoxio.agent.tools.market.InstrumentResolution
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.Region
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.time.format.DateTimeFormatter

/**
 * Strict validation for the arguments the model passes to market, news, macro and chart tools.
 *
 * Every helper here either resolves the input to a canonical value or reports a clear, model
 * readable rejection that the tool turns into an error brief.
 *
 * @author RollW
 */
object ToolArguments {

    private const val DATE_FORMAT = "yyyy-MM-dd"
    private const val DATE_TIME_FORMAT = "yyyy-MM-dd HH:mm:ss"
    private val LOCAL_DATE_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern(DATE_TIME_FORMAT)

    /**
     * Parses a canonical [instrumentId] string (e.g. "STOCK.CN.600519") into an [InstrumentId].
     *
     * The id is parsed via [InstrumentId.parse]. A blank or malformed value is rejected with a model
     * readable error so the tool can return an error brief instead of throwing.
     *
     * @param instrumentId the canonical "TYPE.REGION.code" id
     * @return a resolution carrying the parsed id or a rejection message
     */
    fun requireInstrument(instrumentId: String): InstrumentResolution {
        if (instrumentId.isBlank()) {
            return InstrumentResolution.rejected("instrumentId is required and must not be blank.")
        }
        return runCatching { InstrumentId.parse(instrumentId) }
            .map { InstrumentResolution.resolved(it) }
            .getOrElse {
                InstrumentResolution.rejected(
                    "Invalid instrumentId '$instrumentId'. Expected format: TYPE.REGION.code, e.g. 'STOCK.CN.600519'.",
                )
            }
    }

    /**
     * Parses [value] as an ISO date (yyyy-MM-dd), returning null when it is malformed so the caller
     * can surface an error brief instead of throwing.
     */
    fun requireDate(value: String): LocalDate? =
        try {
            LocalDate.parse(value.trim())
        } catch (_: DateTimeParseException) {
            null
        }

    /**
     * Parses [value] as a time filter, accepting either a plain ISO date (treated as the start of
     * that day) or a full ISO offset date-time. Mutation tools that affect pricing must use
     * [requireTradeDateTime] instead.
     */
    fun requireInstant(value: String): OffsetDateTime? {
        val trimmed = value.trim()
        runCatching { OffsetDateTime.parse(trimmed) }.getOrNull()?.let { return it }
        return runCatching { LocalDate.parse(trimmed) }
            .getOrNull()
            ?.atStartOfDay()
            ?.atOffset(ZoneOffset.UTC)
    }

    /**
     * Parses an exact trade time. Date-only values are rejected because trade price resolution is
     * time-sensitive. Local date-times are interpreted in the instrument's exchange timezone.
     */
    fun requireTradeDateTime(value: String, instrumentId: InstrumentId): OffsetDateTime? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            return null
        }
        runCatching { OffsetDateTime.parse(trimmed) }.getOrNull()?.let {
            return it
        }
        return parseLocalDateTime(trimmed)
            ?.atZone(zoneOf(instrumentId.region))
            ?.toOffsetDateTime()
    }

    private fun parseLocalDateTime(value: String): LocalDateTime? {
        runCatching { LocalDateTime.parse(value, LOCAL_DATE_TIME_FORMATTER) }.getOrNull()?.let {
            return it
        }
        return runCatching { LocalDateTime.parse(value) }.getOrNull()
    }

    private fun zoneOf(region: Region): ZoneId {
        return when (region) {
            Region.CN -> ZoneId.of("Asia/Shanghai")
            Region.HK -> ZoneId.of("Asia/Hong_Kong")
            Region.US -> ZoneId.of("America/New_York")
            Region.GLOBAL -> ZoneId.of("UTC")
        }
    }

    /**
     * Returns [value] when it is strictly positive, otherwise null so the caller can reject a zero or
     * negative amount.
     */
    fun requirePositiveAmount(value: Double): Double? =
        if (value > 0.0) value else null

    /**
     * Clamps a requested count into a sane range so a tool never fetches an unbounded window or a non
     * positive one.
     *
     * @param value the requested count
     * @param max the inclusive upper bound
     */
    fun coerceLimit(value: Int, max: Int): Int = value.coerceIn(1, max)

    /**
     * The human readable date format error briefs reference, so a tool does not restate the literal.
     */
    fun dateFormat(): String = DATE_FORMAT

    /**
     * The human readable date-time format error briefs reference.
     */
    fun tradeDateTimeFormat(): String = DATE_TIME_FORMAT
}
