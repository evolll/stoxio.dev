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
import java.time.OffsetDateTime
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Join table linking one stored article to one instrument symbol. A single article can be
 * associated with many symbols without duplicating the article row.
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
    var symbol: String = ""

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = MarketNewsSymbolResourceKind

    override fun getCreateTime(): OffsetDateTime = createTimeColumn

    override fun getUpdateTime(): OffsetDateTime = updateTimeColumn

    @PrePersist
    fun onCreate() {
        val now = OffsetDateTime.now()
        createTimeColumn = now
        updateTimeColumn = now
    }

    @PreUpdate
    fun onUpdate() {
        updateTimeColumn = OffsetDateTime.now()
    }
}
