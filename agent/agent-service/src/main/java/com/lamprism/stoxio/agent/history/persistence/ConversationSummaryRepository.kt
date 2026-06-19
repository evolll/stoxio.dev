package com.lamprism.stoxio.agent.history.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Stores per-conversation compaction summaries. At most one [ConversationSummaryStatus.ACTIVE] row
 * exists per conversation (the one projected into the model window); superseded rows are marked
 * [ConversationSummaryStatus.STALE].
 *
 * @author RollW
 */
@Repository
class ConversationSummaryRepository(
    conversationSummaryDao: ConversationSummaryDao,
) : CommonRepository<ConversationSummaryEntity, String>(conversationSummaryDao) {

    /** The conversation's current active summary, or null if it has never been compacted. */
    fun findActive(conversationId: String): ConversationSummaryEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(ConversationSummaryEntity_.conversationId), conversationId),
                    cb.equal(root.get(ConversationSummaryEntity_.status), ConversationSummaryStatus.ACTIVE),
                )
            },
            Sort.by(Sort.Direction.DESC, ConversationSummaryEntity_.CREATED_AT),
        ).firstOrNull()

    /** Marks every active summary of [conversationId] stale, so a fresh one can take over. */
    @Transactional
    fun markAllStale(conversationId: String) {
        val active = findAll { root, _, cb ->
            cb.and(
                cb.equal(root.get(ConversationSummaryEntity_.conversationId), conversationId),
                cb.equal(root.get(ConversationSummaryEntity_.status), ConversationSummaryStatus.ACTIVE),
            )
        }
        if (active.isEmpty()) {
            return
        }
        active.forEach { it.status = ConversationSummaryStatus.STALE }
        saveAll(active)
    }
}
