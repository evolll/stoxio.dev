package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.fund.collector.DisclosedFundConstituent
import com.lamprism.stoxio.market.fund.collector.FundCompositionCompleteness
import java.math.BigDecimal
import java.time.LocalDate
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses EastMoney mobile fund position disclosures into fund/ETF constituents.
 *
 * @author RollW
 */
class EastMoneyFundPositionParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(body: String): List<DisclosedFundConstituent> {
        return parse(body.toByteArray(Charsets.UTF_8))
    }

    fun parse(body: ByteArray): List<DisclosedFundConstituent> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        if (!root.path("Success").asBoolean(false)) {
            return emptyList()
        }
        val reportDate = reportDate(root) ?: return emptyList()
        val completeness = FundCompositionCompleteness.of(reportDate)
        val position = root.path("Datas").path("InverstPosition")
        if (!position.isObject) {
            return emptyList()
        }
        return buildList {
            parseEtf(position, root, reportDate, completeness)?.let { add(it) }
            addAll(parseFundOfFunds(position, reportDate, completeness))
            addAll(parseBonds(position, reportDate, completeness))
            parseCash(root, reportDate, completeness)?.let { add(it) }
        }
    }

    private fun parseEtf(
        position: JsonNode,
        root: JsonNode,
        reportDate: LocalDate,
        completeness: CompositionCompleteness,
    ): DisclosedFundConstituent? {
        val code = position.path("ETFCODE").asString("").trim().ifEmpty { return null }
        val weight = fundWeight(root, reportDate)
        if (weight <= 0.0) {
            return null
        }
        return DisclosedFundConstituent(
            instrumentId = InstrumentId.of(InstrumentType.ETF, Region.CN, code).canonical,
            weightPercent = BigDecimal.valueOf(weight),
            shares = null,
            marketValue = null,
            reportDate = reportDate,
            completeness = completeness,
        )
    }

    private fun parseFundOfFunds(
        position: JsonNode,
        reportDate: LocalDate,
        completeness: CompositionCompleteness,
    ): List<DisclosedFundConstituent> {
        val rows = position.path("fundfofs")
        if (!rows.isArray) {
            return emptyList()
        }
        return rows.mapNotNull { row -> parseFund(row, reportDate, completeness) }
    }

    private fun parseFund(
        row: JsonNode,
        reportDate: LocalDate,
        completeness: CompositionCompleteness,
    ): DisclosedFundConstituent? {
        val code = row.path("TZJJDM").asString("").trim().ifEmpty { return null }
        val weight = row.path("ZJZBL").asString("").trim().toDoubleOrNull() ?: return null
        if (weight <= 0.0) {
            return null
        }
        return DisclosedFundConstituent(
            instrumentId = InstrumentId.of(InstrumentType.FUND, Region.CN, code).canonical,
            weightPercent = BigDecimal.valueOf(weight),
            shares = null,
            marketValue = null,
            reportDate = reportDate,
            completeness = completeness,
        )
    }

    private fun parseBonds(
        position: JsonNode,
        reportDate: LocalDate,
        completeness: CompositionCompleteness,
    ): List<DisclosedFundConstituent> {
        val rows = position.path("fundboods")
        if (!rows.isArray) {
            return emptyList()
        }
        return rows.mapNotNull { row -> parseBond(row, reportDate, completeness) }
    }

    private fun parseBond(
        row: JsonNode,
        reportDate: LocalDate,
        completeness: CompositionCompleteness,
    ): DisclosedFundConstituent? {
        val code = row.path("ZQDM").asString("").trim().ifEmpty { return null }
        val weight = row.path("ZJZBL").asString("").trim().toDoubleOrNull() ?: return null
        if (weight <= 0.0) {
            return null
        }
        return DisclosedFundConstituent(
            instrumentId = InstrumentId.of(InstrumentType.BOND, Region.CN, code).canonical,
            weightPercent = BigDecimal.valueOf(weight),
            shares = null,
            marketValue = null,
            reportDate = reportDate,
            completeness = completeness,
        )
    }

    private fun parseCash(
        root: JsonNode,
        reportDate: LocalDate,
        completeness: CompositionCompleteness,
    ): DisclosedFundConstituent? {
        val allocation = allocation(root, reportDate) ?: return null
        val weight = allocationWeight(allocation, CASH_FIELD)
        if (weight <= 0.0) {
            return null
        }
        return DisclosedFundConstituent(
            instrumentId = InstrumentId.of(
                InstrumentType.CURRENCY,
                Region.CN,
                InstrumentCurrency.of(InstrumentType.CURRENCY, Region.CN),
            ).canonical,
            weightPercent = BigDecimal.valueOf(weight),
            shares = null,
            marketValue = null,
            reportDate = reportDate,
            completeness = completeness,
        )
    }

    private fun reportDate(root: JsonNode): LocalDate? {
        val expansion = root.path("Expansion").asString("").trim()
        return runCatching { LocalDate.parse(expansion) }.getOrNull()
    }

    private fun fundWeight(root: JsonNode, reportDate: LocalDate): Double {
        val allocation = allocation(root, reportDate) ?: return 0.0
        return allocationWeight(allocation, FUND_FIELD)
    }

    private fun allocation(root: JsonNode, reportDate: LocalDate): JsonNode? {
        val allocation = root.path("Datas").path("AssetAllocation").path(reportDate.toString())
        if (!allocation.isArray || allocation.isEmpty) {
            return null
        }
        return allocation.first()
    }

    private fun allocationWeight(allocation: JsonNode, field: String): Double {
        return allocation.path(field).asString("").trim().toDoubleOrNull() ?: 0.0
    }

    companion object {
        private const val FUND_FIELD = "JJ"
        private const val CASH_FIELD = "HB"
    }
}
