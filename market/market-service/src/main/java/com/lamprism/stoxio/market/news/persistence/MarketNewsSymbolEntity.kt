package com.lamprism.stoxio.market.news.persistence

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Join table linking one stored article to one instrument. A single article can be associated with
 * many instruments without duplicating the article row.
 *
 * This is internal data, so it uses a simple auto-increment primary key.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "market_news_symbol",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_market_news_symbol", columnNames = ["news_resource_id", "symbol"]),
    ],
    indexes = [
        Index(name = "idx_market_news_symbol_symbol", columnList = "symbol"),
    ],
)
class MarketNewsSymbolEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long? = null

    @Column(name = "news_resource_id", nullable = false, length = 64)
    var newsResourceId: String = ""

    @Column(name = "symbol", nullable = false, length = 32)
    var instrumentId: String = ""

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = MarketNewsSymbolResourceKind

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
}
