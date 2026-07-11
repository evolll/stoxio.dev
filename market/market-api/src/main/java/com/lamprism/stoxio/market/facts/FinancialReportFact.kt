package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.common.Money
import java.time.Instant
import java.time.LocalDate

/**
 * One disclosed financial report fact.
 *
 * @author RollW
 */
data class FinancialReportFact(
    override val asOf: Instant,
    override val source: String,
    val reportPeriod: LocalDate,
    val reportType: FinancialReportType,
    val revenue: Money?,
    val netProfit: Money?,
    val roePercent: Double?,
    val revenueYearOverYearPercent: Double?,
    val netProfitYearOverYearPercent: Double?,
    val grossMarginPercent: Double?,
    override val status: InstrumentFactStatus = InstrumentFactStatus.AVAILABLE,
    override val warning: String? = null,
    override val type: InstrumentSnapshotType = InstrumentSnapshotType.FINANCIAL_REPORT,
) : InstrumentFact
