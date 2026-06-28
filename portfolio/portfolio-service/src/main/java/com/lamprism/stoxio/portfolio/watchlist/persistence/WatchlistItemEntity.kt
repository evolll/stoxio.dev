package com.lamprism.stoxio.portfolio.watchlist.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.watchlist.WatchlistItem
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for one watchlist entry. Maps to table watchlist_item with a unique constraint
 * on user and instrument so a user cannot watch the same instrument twice.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "watchlist_item",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_watchlist_user_instrument", columnNames = ["user_id", "instrument_id"]),
    ],
)
class WatchlistItemEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0L

    @Column(name = "instrument_id", nullable = false, length = 32)
    var instrumentId: String = ""

    @Column(name = "added_at", nullable = false)
    var addedAt: Instant = Instant.EPOCH

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = WatchlistItemResourceKind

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
     * Converts this row to its domain model.
     */
    fun toWatchlistItem(): WatchlistItem = WatchlistItem(
        userId = userId,
        instrumentId = InstrumentId.parse(instrumentId),
        addedAt = addedAt,
    )
}
