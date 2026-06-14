package com.lamprism.stoxio.portfolio.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

@Dao
public interface TransactionRecordDao extends CommonDao<TransactionRecordEntity, String> {}
