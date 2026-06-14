package com.lamprism.stoxio.user.repository

import org.springframework.data.jpa.repository.JpaRepository

/**
 * @author RollW
 */
interface UserPreferenceRepository : JpaRepository<UserPreferenceEntity, UserPreferenceId> {

    fun findByUserId(userId: Long): List<UserPreferenceEntity>

    fun findByUserIdAndPrefKey(userId: Long, prefKey: String): UserPreferenceEntity?

    fun deleteByUserIdAndPrefKey(userId: Long, prefKey: String)
}
