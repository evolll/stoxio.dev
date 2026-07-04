package com.lamprism.stoxio.market.candle.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface CandleDao extends CommonDao<CandleEntity, Long> {
}
