package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.macro.MacroCollector
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.policy.MacroRecentWindow
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects China's monthly national urban surveyed unemployment rate.
 *
 * @author RollW
 */
@Service
@Order(5)
class NbsUrbanUnemploymentCollector(
    private val client: NbsUrbanUnemploymentClient,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) : MacroCollector {

    private val valueNormalizer = MacroValueNormalizer()

    override val sourceName: String = "nbs"

    override fun indicators(region: MacroRegion): Set<MacroIndicator> =
        if (region == MacroRegion.CN) setOf(MacroIndicatorCatalog.UNEMPLOYMENT) else emptySet()

    override fun supports(region: MacroRegion, indicator: MacroIndicator): Boolean =
        region == MacroRegion.CN && indicator == MacroIndicatorCatalog.UNEMPLOYMENT

    override fun fetch(
        region: MacroRegion,
        indicator: MacroIndicator,
        context: SourceRequestContext?,
    ): List<MacroDataPoint> {
        if (!supports(region, indicator)) {
            return emptyList()
        }
        val today = LocalDate.now(clock)
        val start = YearMonth.from(MacroRecentWindow.earliestDate(indicator, today))
        val end = YearMonth.from(today)
        val body = runCatching { client.getObservations(start, end, context) }
            .getOrElse { cause -> unavailable(cause) }
        return MacroRecentWindow.filter(parse(body), indicator)
    }

    private fun parse(body: ByteArray): List<MacroDataPoint> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: unavailable()
        if (!root.path("success").asBoolean(false)) {
            unavailable()
        }
        val data = root.path("data")
        if (!data.isArray) {
            unavailable()
        }
        return data.mapNotNull(::parseMonth)
    }

    private fun parseMonth(node: JsonNode): MacroDataPoint? {
        val month = parseMonthCode(node.path("code").asString("")) ?: return null
        val observation = node.path("values")
            .takeIf(JsonNode::isArray)
            ?.firstOrNull { value ->
                value.path("_id").asString("") == NbsUrbanUnemploymentClient.INDICATOR_ID
            } ?: return null
        val value = valueNormalizer.parse(observation.path("value").asString(""), PERCENT_UNIT, PERCENT_UNIT)
            ?: return null
        return MacroDataPoint(
            indicator = MacroIndicatorCatalog.UNEMPLOYMENT,
            region = MacroRegion.CN,
            date = month.atEndOfMonth(),
            value = value,
            period = month.toString(),
        )
    }

    private fun parseMonthCode(code: String): YearMonth? {
        if (code.length < MONTH_CODE_LENGTH) {
            return null
        }
        val year = code.substring(0, YEAR_LENGTH).toIntOrNull() ?: return null
        val month = code.substring(YEAR_LENGTH, MONTH_CODE_LENGTH).toIntOrNull() ?: return null
        return runCatching { YearMonth.of(year, month) }.getOrNull()
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_MACRO_SOURCE_UNAVAILABLE)
    }

    private fun unavailable(cause: Throwable): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_MACRO_SOURCE_UNAVAILABLE, cause)
    }

    private companion object {
        private const val PERCENT_UNIT = "%"
        private const val YEAR_LENGTH = 4
        private const val MONTH_CODE_LENGTH = 6
    }
}
