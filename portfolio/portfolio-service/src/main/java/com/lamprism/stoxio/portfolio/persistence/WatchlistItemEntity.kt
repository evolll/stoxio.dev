package com.lamprism.stoxio.portfolio.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.portfolio.WatchlistItem
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.OffsetDateTime
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for one watchlist entry. Maps to table watchlist_item with a unique constraint
 * on user and symbol so a user cannot watch the same symbol twice.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "watchlist_item",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_watchlist_user_symbol", columnNames = ["user_id", "symbol"]),
    ],
)
class WatchlistItemEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64)
    var id: String = ""

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "symbol", nullable = false, length = 32)
    var symbol: String = ""

    @Column(name = "added_at", nullable = false)
    var addedAt: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = WatchlistItemResourceKind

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

    /**
     * Converts this row to its domain model.
     */
    fun toWatchlistItem(): WatchlistItem = WatchlistItem(
        userId = userId,
        instrumentId = symbol,
        addedAt = addedAt,
    )
}
