package com.lamprism.stoxio.portfolio.analysis.pnl.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface DailyPnlDao extends CommonDao<DailyPnlEntity, Long> {
}
