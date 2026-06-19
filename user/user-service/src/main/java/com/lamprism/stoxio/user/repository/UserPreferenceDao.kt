package com.lamprism.stoxio.user.repository

import com.lamprism.stoxio.common.data.CommonDao
import com.lamprism.stoxio.common.data.Dao

/**
 * @author RollW
 */
@Dao
@JvmDefaultWithoutCompatibility
interface UserPreferenceDao : CommonDao<UserPreferenceEntity, Long> {
}
