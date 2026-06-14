package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.OffsetDateTime
import org.hibernate.annotations.Generated
import org.hibernate.generator.EventType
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
class BoardMembershipEntity : DataEntity<String> {

    @Column(name = "id", nullable = false, insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null

    @Id
    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "board_id", nullable = false, length = 64)
    var boardId: String = ""

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = resourceId.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = BoardMembershipResourceKind

    override fun getCreateTime(): OffsetDateTime = createTimeColumn

    override fun getUpdateTime(): OffsetDateTime = updateTimeColumn

    @PrePersist
    fun onCreate() {
        val now = OffsetDateTime.now()
        createTimeColumn = now
        updateTimeColumn = now
    }
}
