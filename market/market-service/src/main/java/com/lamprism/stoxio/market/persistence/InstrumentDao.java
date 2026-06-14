package com.lamprism.stoxio.market.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

@Dao
public interface InstrumentDao extends CommonDao<InstrumentEntity, String> {
}
