package com.lamprism.stoxio.market.fund.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.fund.DisclosureLevel
import com.lamprism.stoxio.market.fund.FundHolding
import com.lamprism.stoxio.market.fund.persistence.FundHoldingEntity.Companion.toEntity
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Access to the fund_holding table: the latest disclosed reporting date for a fund (optionally
 * scoped to a disclosure level), the rows of a given reporting date, and the reporting-date refresh
 * the collector uses. Rows are keyed by the fund's canonical instrument id.
 *
 * @author RollW
 */
@Component
class FundHoldingRepository(
    fundHoldingDao: FundHoldingDao,
) : CommonRepository<FundHoldingEntity, Long>(fundHoldingDao) {

    /**
     * Returns the most recently disclosed reporting date stored for [fundInstrumentId], optionally
     * restricted to a disclosure [level] (for example the latest INTERIM_ANNUAL full disclosure), or
     * null when none is stored.
     */
    fun latestReportDate(fundInstrumentId: InstrumentId, level: DisclosureLevel? = null): LocalDate? =
        findAll(
            { root, _, cb ->
                val byFund = cb.equal(root.get(FundHoldingEntity_.fundInstrumentId), fundInstrumentId)
                if (level == null) {
                    byFund
                } else {
                    cb.and(
                        byFund,
                        cb.equal(root.get(FundHoldingEntity_.disclosureLevel), level),
                    )
                }
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, FundHoldingEntity_.REPORT_DATE)),
        ).content.firstOrNull()?.reportDate

    /**
     * Returns the stored holdings for [fundInstrumentId] on [reportDate], ordered by weight descending
     * so the read shape matches the disclosure.
     */
    fun findByFundAndReportDate(fundInstrumentId: InstrumentId, reportDate: LocalDate): List<FundHoldingEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(FundHoldingEntity_.fundInstrumentId), fundInstrumentId),
                    cb.equal(root.get(FundHoldingEntity_.reportDate), reportDate),
                )
            },
            Sort.by(Sort.Direction.DESC, FundHoldingEntity_.WEIGHT_PERCENT),
        )

    /**
     * Refreshes stored rows for [fundInstrumentId] on [reportDate]. Does nothing when [holdings] is
     * empty or the incoming report matches the stored report, so a repeated collection of the same
     * disclosure does not churn rows or hit the unique constraint.
     */
    @Transactional
    fun refreshReportDate(fundInstrumentId: InstrumentId, reportDate: LocalDate, holdings: List<FundHolding>) {
        if (holdings.isEmpty()) {
            return
        }
        val normalizedHoldings = normalizedHoldings(holdings)
        if (normalizedHoldings.isEmpty()) {
            return
        }
        if (sameReport(fundInstrumentId, reportDate, normalizedHoldings)) {
            return
        }
        delete { root, _, cb ->
            cb.and(
                cb.equal(root.get(FundHoldingEntity_.fundInstrumentId), fundInstrumentId),
                cb.equal(root.get(FundHoldingEntity_.reportDate), reportDate),
            )
        }
        flush()
        saveAll(normalizedHoldings.map { it.toEntity(fundInstrumentId) })
    }

    private fun normalizedHoldings(holdings: List<FundHolding>): List<FundHolding> {
        val rows = LinkedHashMap<String, FundHolding>()
        for (holding in holdings) {
            val holdingId = runCatching { InstrumentId.parse(holding.instrumentId) }.getOrNull()
                ?: continue
            rows.putIfAbsent(holdingId.canonical, holding.copy(instrumentId = holdingId.canonical))
        }
        return rows.values.toList()
    }

    private fun sameReport(
        fundInstrumentId: InstrumentId,
        reportDate: LocalDate,
        holdings: List<FundHolding>,
    ): Boolean {
        val existing = findByFundAndReportDate(fundInstrumentId, reportDate)
            .map { entity -> HoldingSnapshot.from(entity) }
            .sortedBy { snapshot -> snapshot.instrumentId }
        val incoming = holdings
            .map { holding -> HoldingSnapshot.from(holding) }
            .sortedBy { snapshot -> snapshot.instrumentId }
        return existing == incoming
    }

    private data class HoldingSnapshot(
        val instrumentId: String,
        val disclosureLevel: DisclosureLevel,
        val weightPercent: Double,
        val shares: String?,
        val marketValue: String?,
    ) {
        companion object {
            fun from(entity: FundHoldingEntity): HoldingSnapshot {
                return HoldingSnapshot(
                    instrumentId = entity.holdingInstrumentId.canonical,
                    disclosureLevel = entity.disclosureLevel,
                    weightPercent = entity.weightPercent,
                    shares = decimalSnapshot(entity.shares),
                    marketValue = decimalSnapshot(entity.marketValue),
                )
            }

            fun from(holding: FundHolding): HoldingSnapshot {
                return HoldingSnapshot(
                    instrumentId = InstrumentId.parse(holding.instrumentId).canonical,
                    disclosureLevel = holding.level,
                    weightPercent = holding.weightPercent,
                    shares = decimalSnapshot(holding.shares),
                    marketValue = decimalSnapshot(holding.marketValue),
                )
            }

            private fun decimalSnapshot(value: BigDecimal?): String? {
                return value?.stripTrailingZeros()?.toPlainString()
            }
        }
    }
}
