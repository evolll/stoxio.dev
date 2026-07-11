package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.common.Money
import java.time.LocalDate

/**
 * Core financial report fields for one disclosed reporting period.
 *
 * @author RollW
 */
data class FinancialReportSnapshotPayload(
    override val source: String,
    val reportPeriod: LocalDate,
    val reportType: FinancialReportType,
    override val sourceRevision: String? = null,
    val revenue: Money? = null,
    val netProfit: Money? = null,
    val roePercent: Double? = null,
    val revenueYearOverYearPercent: Double? = null,
    val netProfitYearOverYearPercent: Double? = null,
    val grossMarginPercent: Double? = null,
    override val snapshotType: InstrumentSnapshotType = InstrumentSnapshotType.FINANCIAL_REPORT,
) : InstrumentSnapshotPayload
