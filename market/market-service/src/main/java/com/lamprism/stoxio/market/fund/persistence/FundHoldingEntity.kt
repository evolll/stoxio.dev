package com.lamprism.stoxio.market.fund.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.DisclosureLevel
import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for one fund's disclosed constituent holding for a reporting date. Maps to
 * table fund_holding, with a unique constraint on (fund_instrument_id, report_date,
 * stock_instrument_id) so re-collecting a reporting date is idempotent, and an index on
 * (fund_instrument_id, disclosure_level, report_date) for the "latest disclosure of this fund at a
 * given level" lookup.
 *
 * Funds disclose holdings on a fixed cadence, so a row is a point-in-time snapshot. [disclosureLevel]
 * is derived from [reportDate] on write (see [DisclosureLevel]) and stored so a level-scoped query
 * stays a plain equality predicate rather than a cross-database month extraction. The constituent's
 * name, live price and change are NOT stored here: they are dynamic and filled at read time from the
 * market feed, so only the relation (canonical fund/constituent ids) and the disclosed
 * weight/shares/market-value are persisted.
 *
 * Both [fundInstrumentId] and [stockInstrumentId] are canonical instrument ids ("TYPE.REGION.code",
 * for example "ETF.CN.510300" and "STOCK.CN.600519"), keeping every cross-row reference in the same
 * id space as quote/candle/portfolio.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "fund_holding",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_fund_holding",
            columnNames = ["fund_instrument_id", "report_date", "stock_instrument_id"],
        ),
    ],
    indexes = [
        Index(
            name = "idx_fund_holding_fund_level_date",
            columnList = "fund_instrument_id, disclosure_level, report_date",
        ),
    ],
)
class FundHoldingEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "fund_instrument_id", nullable = false, length = 64)
    var fundInstrumentId: InstrumentId = InstrumentId(InstrumentType.FUND, Region.CN, "")

    @Column(name = "report_date", nullable = false)
    var reportDate: LocalDate = LocalDate.EPOCH

    @Enumerated(EnumType.STRING)
    @Column(name = "disclosure_level", nullable = false, length = 32)
    var disclosureLevel: DisclosureLevel = DisclosureLevel.QUARTERLY

    @Column(name = "stock_instrument_id", nullable = false, length = 64)
    var stockInstrumentId: InstrumentId = InstrumentId(InstrumentType.STOCK, Region.CN, "")

    @Column(name = "weight_percent", nullable = false, precision = 12, scale = 6)
    var weightPercent: Double = 0.0

    @Column(name = "shares", nullable = true, precision = 20, scale = 6)
    var shares: BigDecimal? = null

    @Column(name = "market_value", nullable = true, precision = 20, scale = 6)
    var marketValue: BigDecimal? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = FundHoldingResourceKind

    @PrePersist
    fun onCreate() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun onUpdate() {
        updatedAt = Instant.now()
    }

    /**
     * Converts this row to its domain model. The constituent's name, live price and change stay null
     * here; the read API fills them from the market feed. The domain [FundHolding.instrumentId] is the
     * constituent's canonical id string.
     */
    fun toFundHolding(): FundHolding = FundHolding(
        instrumentId = stockInstrumentId.canonical,
        name = null,
        weightPercent = weightPercent,
        shares = shares,
        marketValue = marketValue,
        reportDate = reportDate,
        level = disclosureLevel,
    )

    companion object {

        /**
         * Builds a persistable row for the fund [fundInstrumentId] from a disclosed [FundHolding].
         * Only the relation and disclosed figures are stored; live fields are ignored.
         */
        @JvmStatic
        fun FundHolding.toEntity(fundInstrumentId: InstrumentId): FundHoldingEntity {
            val holding = this
            return FundHoldingEntity().also { entity ->
                entity.fundInstrumentId = fundInstrumentId
                entity.reportDate = holding.reportDate
                entity.disclosureLevel = holding.level
                entity.stockInstrumentId = InstrumentId.parse(holding.instrumentId)
                entity.weightPercent = holding.weightPercent
                entity.shares = holding.shares
                entity.marketValue = holding.marketValue
            }
        }
    }
}
