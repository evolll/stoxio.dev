package com.lamprism.stoxio.portfolio.event.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface InstrumentEventDao extends CommonDao<InstrumentEventEntity, Long> {
}
