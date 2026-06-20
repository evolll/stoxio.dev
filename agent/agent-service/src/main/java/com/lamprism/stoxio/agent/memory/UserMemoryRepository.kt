package com.lamprism.stoxio.agent.memory

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Stores durable per-user memories. Queries are always scoped to one user.
 *
 * The two-tier index design:
 * - [listIndexForUser] returns only the index fields (`name` + `description`), used by
 *   [com.lamprism.stoxio.agent.config.SystemPromptProvider] to build the lightweight Memory Index
 *   block injected into every prompt.
 * - [findByName] fetches the full entity (including [UserMemoryEntity.content]), used by the
 *   `recallMemory` tool when the model decides an entry is relevant.
 *
 * @author RollW
 */
@Repository
class UserMemoryRepository(
    userMemoryDao: UserMemoryDao,
) : CommonRepository<UserMemoryEntity, String>(userMemoryDao) {

    /**
     * Every entry for [userId], newest first, with only the index columns populated. The model sees
     * one line per entry in the prompt and decides whether to call `recallMemory` for the full text.
     */
    fun listForUser(userId: Long): List<UserMemoryEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(UserMemoryEntity_.userId), userId) },
            Sort.by(Sort.Direction.DESC, UserMemoryEntity_.UPDATED_AT),
        )

    fun findByName(userId: Long, name: String): UserMemoryEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(UserMemoryEntity_.userId), userId),
                cb.equal(root.get(UserMemoryEntity_.name), name),
            )
        }.orElse(null)

    fun findByIdOrNull(id: String): UserMemoryEntity? =
        findById(id).orElse(null)

    @Transactional
    fun upsertByName(
        id: String,
        userId: Long,
        name: String,
        description: String,
        content: String,
        type: MemoryEntryType,
    ): UserMemoryEntity {
        val existing = findByName(userId, name)
        if (existing != null) {
            existing.description = description
            existing.content = content
            existing.type = type
            return save(existing)
        }
        val entity = UserMemoryEntity().apply {
            this.id = id
            this.userId = userId
            this.name = name
            this.description = description
            this.content = content
            this.type = type
        }
        return save(entity)
    }

    @Transactional
    fun deleteByName(userId: Long, name: String): Boolean {
        val existing = findByName(userId, name) ?: return false
        delete(existing)
        return true
    }
}
