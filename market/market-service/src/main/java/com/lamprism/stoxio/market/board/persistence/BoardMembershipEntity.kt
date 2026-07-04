package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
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
 * Persistent storage for one instrument-to-board membership. Maps to table board_membership, with a
 * unique constraint on (board_id, instrument_id) so re-collecting a membership is idempotent and an
 * index on instrument_id for the "boards of this instrument" lookup.
 *
 * Both ids are self-owned canonical ids: [boardId] is "BOARD_TYPE.slug" and [instrumentId] is
 * "TYPE.code".
 *
 * @author RollW
 */
@Entity
@Table(
    name = "board_membership",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_board_membership", columnNames = ["board_id", "instrument_id"]),
    ],
    indexes = [Index(name = "idx_board_membership_instrument", columnList = "instrument_id")],
)
class BoardMembershipEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "board_id", nullable = false, length = 64)
    var boardId: String = ""

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: InstrumentId = InstrumentId(InstrumentType.STOCK, Region.CN, "")

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = BoardMembershipResourceKind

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
