package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardType
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for a classification board. Maps to table board, keyed by the self-owned
 * canonical id ("BOARD_TYPE.slug").
 *
 * The upstream board codes are kept in [sourceCodes] as a JSON object keyed by source name, so the
 * external id never depends on any one platform and adding a source is a new map entry rather than a
 * schema change.
 *
 * @author RollW
 */
@Entity
@Table(name = "board")
class BoardEntity : DataEntity<String> {

    @Id
    @Column(name = "id", nullable = false, length = 64, unique = true)
    var id: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    var type: BoardType = BoardType.INDUSTRY

    @Column(name = "name", nullable = false, length = 128)
    var name: String = ""

    @Convert(converter = StringMapAttributeConverter::class)
    @Column(name = "source_codes", nullable = true)
    var sourceCodes: Map<String, String> = emptyMap()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = BoardResourceKind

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
    fun toBoard(): Board = Board(
        id = id,
        type = type,
        name = name,
        sourceCodes = sourceCodes,
    )
}
