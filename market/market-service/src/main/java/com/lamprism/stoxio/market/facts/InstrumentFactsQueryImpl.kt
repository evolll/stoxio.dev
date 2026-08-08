package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.facts.collector.InstrumentSnapshotCollectorRegistry
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Reads model-facing typed facts from normalized instrument snapshots.
 *
 * @author RollW
 */
@Service
class InstrumentFactsQueryImpl(
    private val instrumentSnapshotProvider: InstrumentSnapshotProvider,
    private val collectorRegistry: InstrumentSnapshotCollectorRegistry,
    private val clock: Clock,
) : InstrumentFactsQuery {

    override fun facts(instrumentId: InstrumentId, reportCount: Int): InstrumentFactsSnapshot {
        val facts = buildList {
            latestValuation(instrumentId)?.let { fact -> add(fact) }
            recentFinancialReports(instrumentId, reportCount).forEach { fact -> add(fact) }
            latestFundSubscriptionRule(instrumentId)?.let { fact -> add(fact) }
        }
        if (facts.isEmpty()) {
            return InstrumentFactsSnapshot(
                instrumentId = instrumentId.canonical,
                generatedAt = Instant.now(clock),
                status = InstrumentFactStatus.UNAVAILABLE,
                warning = "No applicable instrument facts are currently available.",
                facts = emptyList(),
            )
        }
        return InstrumentFactsSnapshot(
            instrumentId = instrumentId.canonical,
            generatedAt = Instant.now(clock),
            status = InstrumentFactStatus.AVAILABLE,
            warning = null,
            facts = facts,
        )
    }

    private fun latestValuation(instrumentId: InstrumentId): ValuationFact? {
        val snapshot = latestSnapshot(instrumentId, InstrumentSnapshotType.VALUATION)
            ?: return null
        val payload = snapshot.payload as? ValuationSnapshotPayload ?: return null
        return ValuationFact(
            asOf = snapshot.observedAt,
            source = payload.source,
            peTtm = payload.peTtm,
            pb = payload.pb,
            marketCapitalization = payload.marketCapitalization,
        )
    }

    private fun recentFinancialReports(
        instrumentId: InstrumentId,
        reportCount: Int,
    ): List<FinancialReportFact> {
        val selected = LinkedHashMap<LocalDate, InstrumentSnapshot>()
        var snapshots = instrumentSnapshotProvider.findRecent(
            instrumentId,
            InstrumentSnapshotType.FINANCIAL_REPORT,
            MAX_REPORT_SCAN_COUNT,
        )
        if (snapshots.size < reportCount.coerceIn(MIN_REPORT_COUNT, MAX_REPORT_COUNT)) {
            val collected = collectorRegistry.collectAll(instrumentId, InstrumentSnapshotType.FINANCIAL_REPORT)
                .map { snapshot -> instrumentSnapshotProvider.save(snapshot) }
            if (collected.isNotEmpty()) {
                snapshots = collected
            }
        }
        for (snapshot in snapshots) {
            val payload = snapshot.payload as? FinancialReportSnapshotPayload ?: continue
            val existing = selected[payload.reportPeriod]
            if (existing == null || shouldReplace(existing, snapshot)) {
                selected[payload.reportPeriod] = snapshot
            }
        }
        return selected.values
            .take(reportCount.coerceIn(MIN_REPORT_COUNT, MAX_REPORT_COUNT))
            .mapNotNull { snapshot -> financialReportFact(snapshot) }
    }

    private fun shouldReplace(existing: InstrumentSnapshot, candidate: InstrumentSnapshot): Boolean {
        val existingPayload = existing.payload as? FinancialReportSnapshotPayload ?: return true
        val candidatePayload = candidate.payload as? FinancialReportSnapshotPayload ?: return false
        if (candidatePayload.reportType == FinancialReportType.ANNUAL &&
            existingPayload.reportType != FinancialReportType.ANNUAL
        ) {
            return true
        }
        return candidate.observedAt.isAfter(existing.observedAt)
    }

    private fun financialReportFact(snapshot: InstrumentSnapshot): FinancialReportFact? {
        val payload = snapshot.payload as? FinancialReportSnapshotPayload ?: return null
        return FinancialReportFact(
            asOf = snapshot.observedAt,
            source = payload.source,
            reportPeriod = payload.reportPeriod,
            reportType = payload.reportType,
            revenue = payload.revenue,
            netProfit = payload.netProfit,
            roePercent = payload.roePercent,
            revenueYearOverYearPercent = payload.revenueYearOverYearPercent,
            netProfitYearOverYearPercent = payload.netProfitYearOverYearPercent,
            grossMarginPercent = payload.grossMarginPercent,
        )
    }

    private fun latestFundSubscriptionRule(instrumentId: InstrumentId): FundSubscriptionRuleFact? {
        val snapshot = latestSnapshot(
            instrumentId,
            InstrumentSnapshotType.FUND_SUBSCRIPTION_RULE,
        ) ?: return null
        val payload = snapshot.payload as? FundSubscriptionRuleSnapshotPayload ?: return null
        return FundSubscriptionRuleFact(
            asOf = snapshot.observedAt,
            source = payload.source,
            channel = payload.channel,
            purchaseAvailability = payload.purchaseAvailability,
            dailyPurchaseLimit = payload.dailyPurchaseLimit,
            dailyPurchaseLimitStatus = payload.dailyPurchaseLimitStatus,
        )
    }

    private fun latestSnapshot(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
    ): InstrumentSnapshot? {
        val stored = instrumentSnapshotProvider.findLatest(instrumentId, type)
        if (stored != null) {
            return stored
        }
        val collected = collectorRegistry.collect(instrumentId, type) ?: return null
        return instrumentSnapshotProvider.save(collected)
    }

    private companion object {
        private const val MIN_REPORT_COUNT = 1
        private const val MAX_REPORT_COUNT = 8
        private const val MAX_REPORT_SCAN_COUNT = 32
    }
}
