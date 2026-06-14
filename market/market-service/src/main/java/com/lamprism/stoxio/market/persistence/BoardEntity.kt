package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.OffsetDateTime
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

    @Column(name = "source_codes", nullable = true)
    var sourceCodes: String? = null

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = id.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = BoardResourceKind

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
    fun toBoard(): Board = Board(
        id = id,
        type = type,
        name = name,
        sourceCodes = MetaJson.parse(sourceCodes),
    )
}
