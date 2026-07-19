package com.lamprism.stoxio.portfolio.trade.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface TradeDao extends CommonDao<TradeEntity, Long> {
}
