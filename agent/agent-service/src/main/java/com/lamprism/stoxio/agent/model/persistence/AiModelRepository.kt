package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.agent.model.AiModelTier
import com.lamprism.stoxio.common.data.CommonRepository
import java.util.Optional
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * @author RollW
 */
@Repository
class AiModelRepository(
    aiModelDao: AiModelDao,
) : CommonRepository<AiModelEntity, Long>(aiModelDao) {

    fun findAllSorted(): List<AiModelEntity> =
        findAll(
            { root, _, cb -> cb.and(cb.conjunction()) },
            Sort.by(Sort.Direction.ASC, AiModelEntity_.TIER),
        )

    fun findEnabled(): List<AiModelEntity> =
        findAll(
            { root, _, cb ->
                cb.and(cb.equal(root.get(AiModelEntity_.enabled), true))
            },
            Sort.by(Sort.Direction.ASC, AiModelEntity_.TIER),
        )

    fun findByResourceId(resourceId: String): Optional<AiModelEntity> =
        findOne { root, _, cb ->
            cb.equal(root.get(AiModelEntity_.resourceId), resourceId)
        }

    fun findByTier(tier: AiModelTier): Optional<AiModelEntity> =
        findOne { root, _, cb ->
            cb.equal(root.get(AiModelEntity_.tier), tier)
        }
}
