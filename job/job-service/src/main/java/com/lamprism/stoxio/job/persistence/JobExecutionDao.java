package com.lamprism.stoxio.job.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface JobExecutionDao extends CommonDao<JobExecutionEntity, Long> {
}
