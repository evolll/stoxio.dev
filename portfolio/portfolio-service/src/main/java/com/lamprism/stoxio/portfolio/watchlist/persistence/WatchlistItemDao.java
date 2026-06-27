package com.lamprism.stoxio.portfolio.watchlist.persistence;

import com.lamprism.stoxio.common.data.CommonDao;
import com.lamprism.stoxio.common.data.Dao;

/**
 * @author RollW
 */
@Dao
public interface WatchlistItemDao extends CommonDao<WatchlistItemEntity, String> {
}
