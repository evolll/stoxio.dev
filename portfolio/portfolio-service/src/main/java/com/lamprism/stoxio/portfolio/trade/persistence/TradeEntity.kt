package com.lamprism.stoxio.portfolio.trade.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.trade.FeeDetail
import com.lamprism.stoxio.portfolio.trade.Trade
import com.lamprism.stoxio.portfolio.trade.TradePriceSource
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.TradeStatus
import jakarta.persistence.Column
import jakarta.persistence.Convert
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
import java.time.OffsetDateTime
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent trade record with dual identity.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "trade",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_trade_resource_id", columnNames = ["resource_id"]),
    ],
    indexes = [
        Index(name = "idx_trade_user_instrument", columnList = "user_id,instrument_id"),
        Index(name = "idx_trade_status", columnList = "status"),
        Index(name = "idx_trade_pending", columnList = "status,updated_at"),
        Index(name = "idx_trade_traded_at", columnList = "traded_at"),
    ],
)
class TradeEntity : DataEntity<Long> {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 8)
    var side: TradeSide = TradeSide.BUY

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    var status: TradeStatus = TradeStatus.PENDING_PRICE

    @Column(name = "amount", nullable = false, precision = 20, scale = 6)
    var amount: BigDecimal = BigDecimal.ZERO

    @Column(name = "input_currency", nullable = false, length = 8)
    var inputCurrency: String = DEFAULT_CURRENCY

    @Column(name = "quantity", precision = 20, scale = 6)
    var quantity: BigDecimal? = null

    @Column(name = "price", precision = 20, scale = 6)
    var price: BigDecimal? = null

    @Column(name = "price_currency", length = 8)
    var priceCurrency: String? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "price_source", length = 32)
    var priceSource: TradePriceSource? = null

    @Column(name = "fx_rate", precision = 20, scale = 10)
    var fxRate: BigDecimal? = null

    @Convert(converter = TradeFeeDetailConverter::class)
    @Column(name = "fee_detail", columnDefinition = "text")
    var feeDetail: FeeDetail? = null

    @Column(name = "traded_at", nullable = false)
    var tradedAt: OffsetDateTime = OffsetDateTime.MIN

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = TradeResourceKind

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

    fun toTrade(): Trade {
        return Trade(
            id = resourceId,
            userId = userId,
            instrumentId = InstrumentId.parse(instrumentId),
            side = side,
            status = status,
            amount = Money.of(amount, inputCurrency),
            quantity = quantity,
            price = price?.let { Money.of(it, priceCurrency ?: inputCurrency) },
            priceSource = priceSource,
            fxRate = fxRate,
            feeDetail = feeDetail,
            tradedAt = tradedAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
