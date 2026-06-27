package com.lamprism.stoxio.portfolio.transaction.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface TransactionRecordDao extends CommonDao<TransactionRecordEntity, String> {
}
