package com.lamprism.stoxio.market.collector.fund.danjuan

import com.lamprism.stoxio.market.DisclosureLevel
import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Danjuan fund detail holdings.
 *
 * @author RollW
 */
@Component
class DanjuanFundHoldingParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(body: String): List<FundHolding> {
        val data = runCatching { objectMapper.readTree(body) }.getOrNull()?.path("data") ?: return emptyList()
        val position = data.path("fund_position")
        val reportDate = reportDate(position) ?: return emptyList()
        val level = DisclosureLevel.of(reportDate)
        val stocks = position.path("stock_list")
        if (!stocks.isArray) {
            return emptyList()
        }
        return stocks.mapNotNull { node -> parseStock(node, reportDate, level) }
    }

    private fun parseStock(node: JsonNode, reportDate: LocalDate, level: DisclosureLevel): FundHolding? {
        val code = node.path("code").asString("").trim()
        if (code.isEmpty()) {
            return null
        }
        val weight = node.path("percent_double").asDouble(node.path("percent").asDouble(0.0))
        if (weight == 0.0) {
            return null
        }
        return FundHolding(
            instrumentId = InstrumentId.of(InstrumentType.STOCK, regionOf(node, code), code).canonical,
            name = node.path("name").asString("").trim().ifEmpty { code },
            weightPercent = weight,
            shares = null,
            marketValue = null,
            reportDate = reportDate,
            level = level,
        )
    }

    private fun reportDate(position: JsonNode): LocalDate? {
        val text = position.path("end_date_str").asString("").trim()
        if (text.isNotEmpty()) {
            return runCatching { LocalDate.parse(text) }.getOrNull()
        }
        val millis = position.path("enddate").asLong(0L)
        if (millis <= 0L) {
            return null
        }
        return Instant.ofEpochMilli(millis).atZone(SHANGHAI).toLocalDate()
    }

    private fun regionOf(node: JsonNode, code: String): Region {
        val xqSymbol = node.path("xq_symbol").asString("").trim().uppercase()
        if (xqSymbol.startsWith("SH") || xqSymbol.startsWith("SZ")) {
            return Region.CN
        }
        if (code.length == HK_CODE_LENGTH && code.all { it.isDigit() }) {
            return Region.HK
        }
        return Region.US
    }

    companion object {
        private const val HK_CODE_LENGTH = 5
        private val SHANGHAI = ZoneId.of("Asia/Shanghai")
    }
}
