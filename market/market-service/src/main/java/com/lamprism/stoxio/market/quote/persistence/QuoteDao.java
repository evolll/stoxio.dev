package com.lamprism.stoxio.market.quote.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface QuoteDao extends CommonDao<QuoteEntity, Long> {
}
