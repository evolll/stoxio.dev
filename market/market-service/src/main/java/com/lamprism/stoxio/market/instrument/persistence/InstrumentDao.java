package com.lamprism.stoxio.market.instrument.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface InstrumentDao extends CommonDao<InstrumentEntity, Long> {
}
