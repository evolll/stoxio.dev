package com.lamprism.stoxio.market.facts.collector.eastmoney

import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.facts.FinancialReportSnapshotPayload
import com.lamprism.stoxio.market.facts.FinancialReportType
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.market.facts.collector.InstrumentSnapshotCollector
import com.lamprism.stoxio.network.health.SourceRequestContext
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Collects A-share core financial report fields from EastMoney's structured data center feed.
 *
 * @author RollW
 */
@Service
@Order(20)
class EastMoneyFinancialReportSnapshotCollector(
    private val client: EastMoneyFinancialReportClient,
    private val objectMapper: ObjectMapper,
) : InstrumentSnapshotCollector {

    private val usSecuCodeCache = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(12))
        .maximumSize(2_000)
        .build<String, String>()

    override val sourceName: String get() = SOURCE_NAME

    override fun supports(instrumentId: InstrumentId, type: InstrumentSnapshotType): Boolean =
        instrumentId.type == InstrumentType.STOCK &&
                instrumentId.region in SUPPORTED_REGIONS &&
                type == InstrumentSnapshotType.FINANCIAL_REPORT

    override fun collect(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        context: SourceRequestContext?,
    ): InstrumentSnapshot? = collectAll(instrumentId, type, context).firstOrNull()

    override fun collectAll(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        context: SourceRequestContext?,
    ): List<InstrumentSnapshot> {
        val descriptor = descriptor(instrumentId, context) ?: return emptyList()
        val body = client.reports(descriptor.reportName, descriptor.secuCode, REPORT_LIMIT, context = context)
        return objectMapper.readTree(body).path("result").path("data")
            .mapNotNull { row -> snapshotOf(instrumentId, type, descriptor, row) }
    }

    private fun snapshotOf(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        descriptor: FinancialReportDescriptor,
        row: JsonNode,
    ): InstrumentSnapshot? {
        val reportPeriod = localDate(row, "REPORT_DATE") ?: return null
        val observedAt = localDate(row, "NOTICE_DATE")?.atStartOfDay()?.toInstant(ZoneOffset.UTC) ?: return null
        val currency = row.path(descriptor.currencyField).asString("").ifBlank { CNY }
        val payload = FinancialReportSnapshotPayload(
            source = SOURCE_NAME,
            sourceRevision = text(row, "UPDATE_DATE"),
            reportPeriod = reportPeriod,
            reportType = reportType(row.path("REPORT_TYPE").asString("")),
            revenue = money(row, descriptor.revenueField, currency),
            netProfit = money(row, descriptor.netProfitField, currency),
            roePercent = decimal(row, descriptor.roeField)?.toDouble(),
            revenueYearOverYearPercent = decimal(row, descriptor.revenueYearOverYearField)?.toDouble(),
            netProfitYearOverYearPercent = decimal(row, descriptor.netProfitYearOverYearField)?.toDouble(),
            grossMarginPercent = decimal(row, descriptor.grossMarginField)?.toDouble(),
        )
        return InstrumentSnapshot(
            instrumentId = instrumentId,
            type = type,
            observedAt = observedAt,
            payload = payload,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
    }

    private fun descriptor(
        instrumentId: InstrumentId,
        context: SourceRequestContext?,
    ): FinancialReportDescriptor? = when (instrumentId.region) {
        Region.CN -> cnDescriptor(instrumentId.code)
        Region.US -> usDescriptor(instrumentId.code, context)
        else -> null
    }

    private fun usDescriptor(ticker: String, context: SourceRequestContext?): FinancialReportDescriptor? {
        val normalizedTicker = ticker.uppercase()
        val secuCode = usSecuCodeCache.get(normalizedTicker) { key -> resolveUsSecuCode(key, context) } ?: return null
        return FinancialReportDescriptor(
            reportName = US_REPORT_NAME,
            secuCode = secuCode,
            revenueField = "OPERATE_INCOME",
            netProfitField = "PARENT_HOLDER_NETPROFIT",
            roeField = "ROE_AVG",
            revenueYearOverYearField = "OPERATE_INCOME_YOY",
            netProfitYearOverYearField = "PARENT_HOLDER_NETPROFIT_YOY",
            grossMarginField = "GROSS_PROFIT_RATIO",
            currencyField = "CURRENCY_ABBR",
        )
    }

    private fun resolveUsSecuCode(ticker: String, context: SourceRequestContext?): String? =
        objectMapper.readTree(client.organizationProfile(ticker, context)).path("result").path("data")
            .firstOrNull()?.path("SECUCODE")?.asString("")?.trim()?.ifEmpty { null }

    private fun cnDescriptor(code: String): FinancialReportDescriptor? {
        val secuCode = when {
            code.startsWith("6") -> "$code.SH"
            code.startsWith("0") || code.startsWith("3") -> "$code.SZ"
            code.startsWith("4") || code.startsWith("8") || code.startsWith("9") -> "$code.BJ"
            else -> null
        } ?: return null
        return FinancialReportDescriptor(
            reportName = CN_REPORT_NAME,
            secuCode = secuCode,
            revenueField = "TOTALOPERATEREVE",
            netProfitField = "PARENTNETPROFIT",
            roeField = "ROEJQ",
            revenueYearOverYearField = "TOTALOPERATEREVETZ",
            netProfitYearOverYearField = "PARENTNETPROFITTZ",
            grossMarginField = "XSMLL",
            currencyField = "CURRENCY",
        )
    }

    private fun reportType(value: String): FinancialReportType = when {
        value.contains("年报") -> FinancialReportType.ANNUAL
        value.contains("中报") || value.contains("半年") -> FinancialReportType.INTERIM
        value.contains("季报") -> FinancialReportType.QUARTERLY
        else -> FinancialReportType.UNKNOWN
    }

    private fun localDate(row: JsonNode, field: String): LocalDate? =
        text(row, field)?.take(10)?.let { value -> runCatching { LocalDate.parse(value) }.getOrNull() }

    private fun text(row: JsonNode, field: String): String? =
        row.path(field).asString("").trim().ifEmpty { null }

    private fun decimal(row: JsonNode, field: String): BigDecimal? =
        row.path(field).asString("").trim().takeIf { value -> value.isNotEmpty() && value != "--" }
            ?.toBigDecimalOrNull()

    private fun money(row: JsonNode, field: String, currency: String): Money? =
        decimal(row, field)?.let { amount -> Money.of(amount, currency) }

    private companion object {
        private const val SOURCE_NAME = "eastmoney-financial-report"
        private const val CN_REPORT_NAME = "RPT_F10_FINANCE_MAINFINADATA"
        private const val US_REPORT_NAME = "RPT_USF10_FN_GMAININDICATOR"
        private const val REPORT_LIMIT = 8
        private const val CNY = "CNY"
        private val SUPPORTED_REGIONS = setOf(Region.CN, Region.US)
    }

    private data class FinancialReportDescriptor(
        val reportName: String,
        val secuCode: String,
        val revenueField: String,
        val netProfitField: String,
        val roeField: String,
        val revenueYearOverYearField: String,
        val netProfitYearOverYearField: String,
        val grossMarginField: String,
        val currencyField: String,
    )
}
