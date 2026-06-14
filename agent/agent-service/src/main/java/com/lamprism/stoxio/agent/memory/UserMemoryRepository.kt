package com.lamprism.stoxio.agent.memory

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Stores durable per-user preferences. Uses a plain EntityManager (no Spring Data) to stay
 * consistent with the base repository pattern.
 *
 * @author RollW
 */
@Repository
class UserMemoryRepository(
    userMemoryDao: UserMemoryDao,
) : CommonRepository<UserMemoryEntity, String>(userMemoryDao) {

    fun find(userId: Long, key: String): UserMemoryEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get<Long>(UserMemoryEntity_.USER_ID), userId),
                cb.equal(root.get<String>(UserMemoryEntity_.KEY), key),
            )
        }.orElse(null)

    fun listForUser(userId: Long): List<UserMemoryEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<Long>(UserMemoryEntity_.USER_ID), userId) },
            Sort.by(Sort.Direction.DESC, UserMemoryEntity_.UPDATE_TIME_COLUMN),
        )

    @Transactional
    fun put(id: String, userId: Long, key: String, value: String) {
        val existing = find(userId, key)
        if (existing != null) {
            existing.value = value
            save(existing)
        } else {
            val entity = UserMemoryEntity().apply {
                this.id = id
                this.userId = userId
                this.key = key
                this.value = value
            }
            save(entity)
        }
    }
}
