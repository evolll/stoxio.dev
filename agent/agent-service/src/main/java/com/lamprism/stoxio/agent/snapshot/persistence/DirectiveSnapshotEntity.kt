package com.lamprism.stoxio.agent.snapshot.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.snapshot.DirectiveSnapshot
import com.lamprism.stoxio.agent.snapshot.DirectiveSnapshotPayload
import com.lamprism.stoxio.agent.snapshot.DirectiveSnapshotPayloadConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Stored historical payload for a directive occurrence.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "directive_snapshot",
    indexes = [
        Index(name = "idx_directive_snapshot_message", columnList = "message_id"),
    ],
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_directive_snapshot_message_index",
            columnNames = ["message_id", "directive_index"],
        ),
    ],
)
class DirectiveSnapshotEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "message_id", nullable = false, length = 64)
    var messageId: String = ""

    @Column(name = "directive_index", nullable = false)
    var directiveIndex: Int = 0

    @Column(name = "card_type", nullable = false, length = 32)
    var cardType: String = ""

    @Column(name = "directive_hash", nullable = false, length = 64)
    var directiveHash: String = ""

    @Convert(converter = DirectiveSnapshotPayloadConverter::class)
    @Column(name = "data", columnDefinition = "text", nullable = false)
    var data: DirectiveSnapshotPayload = DirectiveSnapshotPayloadConverter.fallbackPayload()

    @Column(name = "schema_version", nullable = false)
    var schemaVersion: Int = 1

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    override val updatedAt: Instant
        get() = createdAt

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = DirectiveSnapshotResourceKind

    @PrePersist
    fun onCreate() {
        createdAt = Instant.now()
    }

    fun toSnapshot(): DirectiveSnapshot = DirectiveSnapshot(
        messageId = messageId,
        directiveIndex = directiveIndex,
        cardType = cardType,
        schemaVersion = schemaVersion,
        payload = data,
        createdAt = createdAt,
    )

    companion object {
        fun create(
            messageId: String,
            directiveIndex: Int,
            cardType: String,
            directiveHash: String,
            data: DirectiveSnapshotPayload,
            schemaVersion: Int,
        ): DirectiveSnapshotEntity = DirectiveSnapshotEntity().apply {
            this.messageId = messageId
            this.directiveIndex = directiveIndex
            this.cardType = cardType
            this.directiveHash = directiveHash
            this.data = data
            this.schemaVersion = schemaVersion
        }
    }
}
