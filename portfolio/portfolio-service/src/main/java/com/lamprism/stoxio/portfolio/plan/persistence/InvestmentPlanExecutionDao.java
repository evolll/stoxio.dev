package com.lamprism.stoxio.portfolio.plan.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * Persistence DAO for investment plan executions.
 *
 * @author RollW
 */
@Dao
public interface InvestmentPlanExecutionDao extends CommonDao<InvestmentPlanExecutionEntity, Long> {
}
