package com.lamprism.stoxio.config.database;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

@Dao
public interface SystemConfigDao extends CommonDao<SystemConfigEntity, String> {
}
