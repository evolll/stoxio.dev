package com.lamprism.stoxio.user.repository

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Access to the user_preference table. Keyed by an auto-increment id with a unique natural key
 * (user_id, pref_key); queries go through Specifications and the generated metamodel rather than
 * JPQL, matching the rest of the codebase.
 *
 * @author RollW
 */
@Repository
class UserPreferenceRepository(
    userPreferenceDao: UserPreferenceDao,
) : CommonRepository<UserPreferenceEntity, Long>(userPreferenceDao) {

    fun findByUserId(userId: Long): List<UserPreferenceEntity> =
        findAll { root, _, cb -> cb.equal(root.get(UserPreferenceEntity_.userId), userId) }

    fun findByUserIdAndPrefKey(userId: Long, prefKey: String): UserPreferenceEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(UserPreferenceEntity_.userId), userId),
                cb.equal(root.get(UserPreferenceEntity_.prefKey), prefKey),
            )
        }.orElse(null)

    @Transactional
    fun deleteByUserIdAndPrefKey(userId: Long, prefKey: String) {
        delete { root, _, cb ->
            cb.and(
                cb.equal(root.get(UserPreferenceEntity_.userId), userId),
                cb.equal(root.get(UserPreferenceEntity_.prefKey), prefKey),
            )
        }
    }
}
