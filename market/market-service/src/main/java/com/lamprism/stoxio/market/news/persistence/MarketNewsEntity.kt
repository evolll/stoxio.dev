package com.lamprism.stoxio.market.news.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.news.MarketNews
import com.lamprism.stoxio.market.news.NewsCategory
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.Lob
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.OffsetDateTime
import org.hibernate.annotations.Generated
import org.hibernate.generator.EventType
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for a normalized news item. Deduplication is based on the URL column
 * (UNIQUE constraint). Articles without a URL are not persisted.
 *
 * Symbol associations live in the market_news_symbol join table so one article maps to many
 * symbols with no row duplication.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "market_news",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_market_news_url", columnNames = ["url"]),
    ],
    indexes = [
        Index(name = "idx_market_news_published_at", columnList = "published_at"),
        Index(name = "idx_market_news_category_published", columnList = "category,published_at"),
    ],
)
class MarketNewsEntity : DataEntity<String> {

    @Column(name = "id", nullable = false, insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null

    @Id
    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 32)
    var category: NewsCategory = NewsCategory.MARKET

    @Column(name = "title", nullable = false, length = 512)
    var title: String = ""

    @Column(name = "summary", nullable = false, length = 2000)
    var summary: String = ""

    @Lob
    @Column(name = "content", nullable = false)
    var content: String = ""

    @Column(name = "source", nullable = false, length = 64)
    var source: String = ""

    @Column(name = "url", nullable = false, length = 1024)
    var url: String = ""

    @Column(name = "published_at", nullable = false)
    var publishedAt: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = resourceId.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = MarketNewsResourceKind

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

    fun toMarketNews(symbol: String? = null): MarketNews = MarketNews(
        id = resourceId,
        category = category,
        symbol = symbol,
        title = title,
        summary = summary,
        content = content,
        source = source,
        url = url,
        publishedAt = publishedAt,
    )

    companion object {

        @JvmStatic
        fun MarketNews.toEntity(): MarketNewsEntity {
            return MarketNewsEntity().also { entity ->
                entity.resourceId = id
                entity.category = category
                entity.title = title
                entity.summary = summary
                entity.content = content
                entity.source = source
                entity.url = url ?: ""
                entity.publishedAt = publishedAt
            }
        }
    }
}
