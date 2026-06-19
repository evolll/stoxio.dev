package com.lamprism.stoxio.market.fund.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.DisclosureLevel
import com.lamprism.stoxio.market.fund.persistence.FundHoldingEntity.Companion.toEntity
import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Access to the fund_holding table: the latest disclosed reporting date for a fund (optionally
 * scoped to a disclosure level), the rows of a given reporting date, and the idempotent
 * reporting-date replacement the collector uses. Rows are keyed by the fund's canonical instrument
 * id.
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
     * Replaces all stored rows for [fundInstrumentId] on [reportDate] with [holdings]. A full replace
     * (rather than per-row upsert) keeps a re-collected reporting date idempotent and drops
     * constituents that left the disclosure. Does nothing when [holdings] is empty, so a failed scrape
     * does not wipe a good disclosure.
     */
    @Transactional
    fun replaceReportDate(fundInstrumentId: InstrumentId, reportDate: LocalDate, holdings: List<FundHolding>) {
        if (holdings.isEmpty()) {
            return
        }
        delete { root, _, cb ->
            cb.and(
                cb.equal(root.get(FundHoldingEntity_.fundInstrumentId), fundInstrumentId),
                cb.equal(root.get(FundHoldingEntity_.reportDate), reportDate),
            )
        }
        saveAll(holdings.map { it.toEntity(fundInstrumentId) })
    }
}
