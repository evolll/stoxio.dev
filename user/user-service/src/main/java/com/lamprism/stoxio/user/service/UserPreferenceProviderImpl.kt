package com.lamprism.stoxio.user.service

import com.lamprism.stoxio.user.UserPreferenceProvider
import com.lamprism.stoxio.user.repository.UserPreferenceEntity
import com.lamprism.stoxio.user.repository.UserPreferenceRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * @author RollW
 */
@Service
class UserPreferenceProviderImpl(
    private val repository: UserPreferenceRepository,
) : UserPreferenceProvider {

    override fun get(userId: Long, key: String, default: String?): String? {
        val entity = repository.findByUserIdAndPrefKey(userId, key)
        return entity?.prefValue ?: default
    }

    override fun getAll(userId: Long): Map<String, String> {
        return repository.findByUserId(userId).associate { it.prefKey to it.prefValue }
    }

    @Transactional
    override fun set(userId: Long, key: String, value: String) {
        val entity = repository.findByUserIdAndPrefKey(userId, key)
            ?: UserPreferenceEntity().apply {
                this.userId = userId
                this.prefKey = key
            }
        entity.prefValue = value
        repository.save(entity)
    }

    @Transactional
    override fun remove(userId: Long, key: String) {
        repository.deleteByUserIdAndPrefKey(userId, key)
    }
}
