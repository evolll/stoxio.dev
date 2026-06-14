package com.lamprism.stoxio.config.database

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.time.OffsetDateTime

/**
 * Repository for the system_config table.
 * Provides find, upsert, and delete operations for configuration entries.
 */
@Repository
class SystemConfigRepository(
    systemConfigDao: SystemConfigDao,
) : CommonRepository<SystemConfigEntity, String>(systemConfigDao) {

    fun find(key: String): SystemConfigEntity? =
        findById(key).orElse(null)

    @Transactional
    fun upsert(key: String, value: String?) {
        val existing = findById(key).orElse(null)
        if (existing != null) {
            existing.value = value
            existing.updateTimeColumn = OffsetDateTime.now()
            save(existing)
        } else {
            val entity = SystemConfigEntity().apply {
                this.key = key
                this.value = value
            }
            save(entity)
        }
    }

    @Transactional
    fun delete(key: String): Boolean {
        val existing = findById(key).orElse(null) ?: return false
        delete(existing)
        return true
    }
}
