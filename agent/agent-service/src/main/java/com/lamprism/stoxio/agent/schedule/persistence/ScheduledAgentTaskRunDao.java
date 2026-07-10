package com.lamprism.stoxio.agent.schedule.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface ScheduledAgentTaskRunDao extends CommonDao<ScheduledAgentTaskRunEntity, Long> {
}
