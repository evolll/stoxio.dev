package com.lamprism.stoxio.portfolio.plan.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * Persistence DAO for investment plans.
 *
 * @author RollW
 */
@Dao
public interface InvestmentPlanDao extends CommonDao<InvestmentPlanEntity, Long> {
}
