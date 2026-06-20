package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.common.data.CommonDao
import com.lamprism.stoxio.common.data.Dao

/**
 * @author RollW
 */
@Dao
interface AiModelDao : CommonDao<AiModelEntity, Long>
