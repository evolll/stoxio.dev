package com.lamprism.stoxio.agent.snapshot.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Stores directive snapshots separately from raw chat messages.
 *
 * @author RollW
 */
@Repository
class DirectiveSnapshotRepository(
    private val directiveSnapshotDao: DirectiveSnapshotDao,
) : CommonRepository<DirectiveSnapshotEntity, Long>(directiveSnapshotDao) {

    fun findByMessageIds(messageIds: Collection<String>): List<DirectiveSnapshotEntity> {
        if (messageIds.isEmpty()) {
            return emptyList()
        }
        return directiveSnapshotDao.findByMessageIdInOrderByMessageIdAscDirectiveIndexAsc(messageIds)
    }

    @Transactional
    fun replaceForMessage(messageId: String, snapshots: List<DirectiveSnapshotEntity>) {
        directiveSnapshotDao.deleteByMessageId(messageId)
        if (snapshots.isNotEmpty()) {
            directiveSnapshotDao.saveAll(snapshots)
        }
    }
}
