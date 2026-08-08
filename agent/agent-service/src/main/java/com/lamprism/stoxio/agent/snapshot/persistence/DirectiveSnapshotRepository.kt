package com.lamprism.stoxio.agent.snapshot.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Stores directive snapshots separately from raw chat messages.
 *
 * @author RollW
 */
@Repository
class DirectiveSnapshotRepository(
    directiveSnapshotDao: DirectiveSnapshotDao,
) : CommonRepository<DirectiveSnapshotEntity, Long>(directiveSnapshotDao) {

    fun findByMessageIds(messageIds: Collection<String>): List<DirectiveSnapshotEntity> {
        if (messageIds.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, _ -> root.get<String>(DirectiveSnapshotEntity_.messageId).`in`(messageIds) },
            Sort.by(
                Sort.Order.asc(DirectiveSnapshotEntity_.MESSAGE_ID),
                Sort.Order.asc(DirectiveSnapshotEntity_.DIRECTIVE_INDEX),
            ),
        )
    }

    @Transactional
    fun replaceForMessage(messageId: String, snapshots: List<DirectiveSnapshotEntity>) {
        val existingSnapshots = findAll { root, _, cb ->
            cb.equal(root.get<String>(DirectiveSnapshotEntity_.messageId), messageId)
        }
        if (existingSnapshots.isNotEmpty()) {
            deleteAllInBatch(existingSnapshots)
        }
        if (snapshots.isNotEmpty()) {
            saveAll(snapshots)
        }
    }
}
